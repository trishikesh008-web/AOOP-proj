package com.slotsnap.config;

import java.io.IOException;
import java.util.Set;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/**
 * Serves the built web client from the same origin as the API.
 *
 * <p>The web client uses client-side routes, so a request for a path that is not a file falls back
 * to {@code index.html} and the router renders the page. API, actuator and documentation paths keep
 * their normal 404, because a wrong API URL must never answer with a web page.
 */
@Configuration
public class WebUiConfig implements WebMvcConfigurer {

  /** First path segments that belong to the backend and must not return the web client. */
  private static final Set<String> BACKEND_SEGMENTS =
      Set.of("api", "actuator", "v3", "swagger-ui", "error");

  @Override
  public void addResourceHandlers(ResourceHandlerRegistry registry) {
    registry
        .addResourceHandler("/**")
        .addResourceLocations("classpath:/static/")
        .resourceChain(true)
        .addResolver(new SpaResourceResolver());
  }

  /** Returns a real file when it exists, otherwise {@code index.html} for a client-side route. */
  static class SpaResourceResolver extends PathResourceResolver {

    private final Resource index = new ClassPathResource("static/index.html");

    @Override
    protected Resource getResource(String path, Resource location) throws IOException {
      if (path.isEmpty()) {
        return indexResource();
      }
      // A real file always wins, so assets and the welcome-page forward to index.html work.
      Resource requested = location.createRelative(path);
      if (!path.endsWith("/") && requested.exists() && requested.isReadable()) {
        return requested;
      }
      if (path.endsWith("/") || isBackendPath(path) || hasFileExtension(path)) {
        return null;
      }
      return indexResource();
    }

    private Resource indexResource() {
      return index.exists() ? index : null;
    }

    private static boolean isBackendPath(String path) {
      int slash = path.indexOf('/');
      return BACKEND_SEGMENTS.contains(slash < 0 ? path : path.substring(0, slash));
    }

    private static boolean hasFileExtension(String path) {
      return path.lastIndexOf('.') > path.lastIndexOf('/');
    }
  }
}
