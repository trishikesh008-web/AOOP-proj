#!/usr/bin/env bash
# End-to-end smoke test against a running SlotSnap backend (Fake payment gateway).
# Usage: scripts/smoke-test.sh [base-url]
set -u
BASE="${1:-http://127.0.0.1:8080}"
OUT=".run/smoke"
mkdir -p "$OUT"
fail=0
pass() { echo "PASS $1"; }
check() { # name actual expected
  if [ "$2" = "$3" ]; then pass "$1"; else echo "FAIL $1 (got $2, want $3)"; fail=1; fi
}

code=$(curl -s -o "$OUT/facilities.json" -w "%{http_code}" "$BASE/api/facilities")
check "public facilities" "$code" "200"
court=$(sed -n 's/.*"courts":\[{"id":{"value":"\([0-9a-f-]*\)".*/\1/p' "$OUT/facilities.json" | head -1)
echo "court=$court"

code=$(curl -s -o "$OUT/login.json" -w "%{http_code}" -X POST "$BASE/api/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"email":"priya@slotsnap.local","password":"Member@12345"}')
check "member login" "$code" "200"
token=$(sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p' "$OUT/login.json")

code=$(curl -s -o "$OUT/classes.json" -w "%{http_code}" "$BASE/api/classes?availableOnly=true")
check "public classes" "$code" "200"
# Create a fresh one-seat class so the waitlist demo is repeatable.
code=$(curl -s -o "$OUT/admin-login.json" -w "%{http_code}" -X POST "$BASE/api/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"email":"admin@slotsnap.local","password":"Admin@12345"}')
check "admin login" "$code" "200"
admin=$(sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p' "$OUT/admin-login.json")
facility=$(sed -n 's/.*"id":"\([0-9a-f-]*\)","name".*/\1/p' "$OUT/facilities.json" | head -1)
trainer=$(curl -s "$BASE/api/trainers/all" | sed -n 's/.*"id":"\([0-9a-f-]*\)".*/\1/p' | head -1)
classHour=$((14 + RANDOM % 3))
classStart=$(date -u -d "tomorrow $classHour:00" +%Y-%m-%dT%H:%M:%SZ)
classEnd=$(date -u -d "tomorrow $((classHour + 1)):00" +%Y-%m-%dT%H:%M:%SZ)
code=$(curl -s -o "$OUT/class-create.json" -w "%{http_code}" -X POST "$BASE/api/admin/classes" \
  -H "Authorization: Bearer $admin" -H "Content-Type: application/json" \
  -d "{\"facilityId\":\"$facility\",\"courtId\":\"$court\",\"trainerId\":\"$trainer\",\"title\":\"Smoke HIIT\",\"description\":\"Smoke test class\",\"sport\":\"GYM\",\"startsAt\":\"$classStart\",\"endsAt\":\"$classEnd\",\"capacity\":1,\"basePrice\":500}")
check "create one-seat class" "$code" "200"
tiny=$(sed -n 's/.*"id"\s*:\s*"\([0-9a-f-]*\)".*/\1/p' "$OUT/class-create.json" | head -1)
echo "class=$tiny"

# Book a random free hour tomorrow (UTC 03:00-17:00 = IST 08:30-22:30) on the first court.
hour=$((2 + RANDOM % 12))
start=$(date -u -d "2 days $hour:00" +%Y-%m-%dT%H:%M:%SZ)
end=$(date -u -d "2 days $((hour + 1)):00" +%Y-%m-%dT%H:%M:%SZ)
echo "slot=$start..$end"
code=$(curl -s -o "$OUT/booking.json" -w "%{http_code}" -X POST "$BASE/api/bookings" \
  -H "Authorization: Bearer $token" -H "Content-Type: application/json" \
  -H "Idempotency-Key: smoke-$RANDOM-$start" \
  -d "{\"courtId\":\"$court\",\"start\":\"$start\",\"end\":\"$end\"}")
check "create court booking" "$code" "201"
booking=$(sed -n 's/.*"id":{"value":"\([0-9a-f-]*\)".*/\1/p' "$OUT/booking.json" | head -1)
echo "booking=$booking"

code=$(curl -s -o "$OUT/payment.json" -w "%{http_code}" -X POST "$BASE/api/bookings/$booking/payments" \
  -H "Authorization: Bearer $token" -H "Idempotency-Key: smoke-pay-$RANDOM-$booking")
check "initiate payment" "$code" "200"
payment=$(sed -n 's/.*"id":{"value":"\([0-9a-f-]*\)".*/\1/p' "$OUT/payment.json" | head -1)
payid=$(sed -n 's/.*"mockPaymentId":"\([^"]*\)".*/\1/p' "$OUT/payment.json")
sig=$(sed -n 's/.*"testSignature":"\([^"]*\)".*/\1/p' "$OUT/payment.json")

code=$(curl -s -o "$OUT/confirmed.json" -w "%{http_code}" -X POST "$BASE/api/payments/$payment/confirm" \
  -H "Authorization: Bearer $token" -H "Content-Type: application/json" \
  -d "{\"gatewayPaymentId\":\"$payid\",\"signature\":\"$sig\"}")
check "confirm payment" "$code" "200"
code=$(curl -s -o "$OUT/booking2.json" -w "%{http_code}" "$BASE/api/bookings/$booking" \
  -H "Authorization: Bearer $token")
check "get booking" "$code" "200"
status=$(sed -n 's/.*"status":"\([A-Z_]*\)".*/\1/p' "$OUT/booking2.json" | head -1)
check "booking confirmed" "$status" "CONFIRMED"

code=$(curl -s -o "$OUT/receipt.pdf" -w "%{http_code}" "$BASE/api/bookings/$booking/receipt.pdf" \
  -H "Authorization: Bearer $token")
check "receipt pdf" "$code" "200"
head -c 5 "$OUT/receipt.pdf" | grep -q '%PDF' && pass "receipt is a PDF" || { echo "FAIL receipt is not a PDF"; fail=1; }

# Waitlist: fill the one-seat class, then a second member is waitlisted at position 1.
code=$(curl -s -o "$OUT/join1.json" -w "%{http_code}" -X POST "$BASE/api/classes/$tiny/join" \
  -H "Authorization: Bearer $token")
check "join last seat" "$code" "200"
grep -q '"confirmed":true' "$OUT/join1.json" && pass "member enrolled" || { echo "FAIL member not enrolled"; fail=1; }

code=$(curl -s -o "$OUT/login2.json" -w "%{http_code}" -X POST "$BASE/api/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"email":"arjun@slotsnap.local","password":"Member@12345"}')
token2=$(sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p' "$OUT/login2.json")
code=$(curl -s -o "$OUT/join2.json" -w "%{http_code}" -X POST "$BASE/api/classes/$tiny/join" \
  -H "Authorization: Bearer $token2")
check "second member waitlisted" "$code" "200"
grep -q '"waitlisted":true' "$OUT/join2.json" && pass "waitlist joined" || { echo "FAIL not waitlisted"; fail=1; }
grep -q '"position":1' "$OUT/join2.json" && pass "waitlist position 1" || { echo "FAIL wrong position"; fail=1; }

echo
if [ "$fail" = "0" ]; then echo "SMOKE OK"; else echo "SMOKE FAILED"; fi
exit "$fail"
