package com.teststeps.thekla4j.http;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;

import com.sun.net.httpserver.HttpServer;
import com.teststeps.thekla4j.http.core.HttpRequest;
import com.teststeps.thekla4j.http.httpRequest.JavaNetHttpClient;
import com.teststeps.thekla4j.http.spp.HttpOptions;
import com.teststeps.thekla4j.http.spp.Request;
import java.net.Authenticator;
import java.net.InetSocketAddress;
import java.net.PasswordAuthentication;
import java.net.ProxySelector;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Behind a proxy that asks for credentials, the client answers with the JVM's default authenticator,
 * as {@link java.net.HttpURLConnection} does.
 */
public class TestJavaNetHttpClientProxyAuthentication {

  private static final String CREDENTIALS = "Basic " +
      Base64.getEncoder().encodeToString("proxy-user:proxy-password".getBytes(StandardCharsets.UTF_8));

  private HttpServer proxy;
  private ProxySelector previousProxySelector;

  @BeforeEach
  public void startProxy() throws Exception {
    proxy = HttpServer.create(new InetSocketAddress(0), 0);
    proxy.createContext("/", exchange -> {
      if (CREDENTIALS.equals(exchange.getRequestHeaders().getFirst("Proxy-Authorization"))) {
        exchange.sendResponseHeaders(200, -1);
      } else {
        exchange.getResponseHeaders().add("Proxy-Authenticate", "Basic realm=\"proxy\"");
        exchange.sendResponseHeaders(407, -1);
      }
      exchange.close();
    });
    proxy.start();

    previousProxySelector = ProxySelector.getDefault();
    ProxySelector.setDefault(ProxySelector.of(proxy.getAddress()));
    Authenticator.setDefault(new Authenticator() {
      @Override
      protected PasswordAuthentication getPasswordAuthentication() {
        return getRequestorType() == RequestorType.PROXY ?
            new PasswordAuthentication("proxy-user", "proxy-password".toCharArray()) :
            null;
      }
    });
  }

  @AfterEach
  public void stopProxy() {
    ProxySelector.setDefault(previousProxySelector);
    Authenticator.setDefault(null);
    proxy.stop(0);
  }

  @Test
  public void answersTheProxyWithTheDefaultAuthenticator() {

    Integer status = JavaNetHttpClient.using(HttpOptions.empty().baseUrl("http://behind.the.proxy"))
        .send(Request.on("/resource"), HttpOptions.empty(), HttpRequest::get)
        .get()
        .statusCode();

    assertThat("the proxy accepted the credentials", status, equalTo(200));
  }
}
