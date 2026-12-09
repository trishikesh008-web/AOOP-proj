package com.slotsnap.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The class-capacity invariant under real concurrency.
 *
 * <p>A one-seat class is joined by 100 different members at the same instant, over HTTP. The seat
 * is claimed with a single {@code UPDATE ... WHERE seats_taken < capacity}, and the losers are
 * appended to the waitlist while holding a row lock on the class, so the expected outcome is
 * exactly one enrolment and waitlist positions 1..99 with no gaps and no server errors.
 */
class ClassJoinConcurrencyIT extends AbstractIntegrationTest {

  private static final int JOINERS = 100;
  private static final int THREADS = JOINERS;

  @Test
  @DisplayName("100 concurrent joins give 1 enrolment and waitlist positions 1..99, with no 5xx")
  void hundredConcurrentJoinsProduceOneEnrolmentAndOrderedWaitlist() throws Exception {
    List<MemberFixture> members =
        IntStream.rangeClosed(1, JOINERS).mapToObj(i -> createMember("join-" + i)).toList();
    Venue venue = createVenue("Concurrency Arena");
    // A free seat means the winner's booking is confirmed immediately, so the enrolment exists.
    UUID classId = createClass(venue, 1, "0.00", hoursFromNow(2), hoursFromNow(3));

    List<JoinResponse> responses = joinTogether(members, classId);

    List<JoinResponse> failed =
        responses.stream().filter(response -> response.status() != 200).toList();
    assertThat(failed).as("every join must succeed: %s", failed).isEmpty();

    assertThat(count("select count(*) from class_enrollment where class_id = ?", classId))
        .as("exactly one member gets the single seat")
        .isEqualTo(1);
    assertThat(count("select count(*) from booking where class_id = ? and kind = 'CLASS'", classId))
        .isEqualTo(1);
    assertThat(count("select seats_taken from fitness_class where id = ?", classId)).isEqualTo(1);

    List<Integer> positions =
        jdbc.queryForList(
            "select position from waitlist_entry where class_id = ? order by position",
            Integer.class,
            classId);
    assertThat(positions)
        .as("the other 99 members queue as positions 1..99 with no gaps or duplicates")
        .containsExactlyElementsOf(IntStream.rangeClosed(1, JOINERS - 1).boxed().toList());
    assertThat(
            count(
                "select count(*) from waitlist_entry where class_id = ? and status = 'WAITING'",
                classId))
        .isEqualTo(JOINERS - 1);
  }

  /** Fires every join at the same moment: all 100 threads wait on a barrier before sending. */
  private List<JoinResponse> joinTogether(List<MemberFixture> members, UUID classId)
      throws Exception {
    ExecutorService pool =
        Executors.newFixedThreadPool(
            THREADS,
            runnable -> {
              Thread thread = new Thread(runnable, "join-it");
              thread.setDaemon(true);
              return thread;
            });
    CyclicBarrier startLine = new CyclicBarrier(members.size());
    List<Future<JoinResponse>> futures = new ArrayList<>();
    try {
      for (MemberFixture member : members) {
        futures.add(
            pool.submit(
                () -> {
                  startLine.await(60, TimeUnit.SECONDS);
                  HttpResponse<String> response =
                      send(authorizedPost("/api/classes/" + classId + "/join", member.token()));
                  return new JoinResponse(response.statusCode(), response.body());
                }));
      }
      List<JoinResponse> responses = new ArrayList<>();
      for (Future<JoinResponse> future : futures) {
        responses.add(future.get(180, TimeUnit.SECONDS));
      }
      return responses;
    } finally {
      pool.shutdownNow();
    }
  }

  /** One HTTP answer, with a short body for failure messages. */
  private record JoinResponse(int status, String body) {

    @Override
    public String toString() {
      String excerpt = body == null ? "" : body.substring(0, Math.min(body.length(), 200));
      return status + " " + excerpt;
    }
  }
}
