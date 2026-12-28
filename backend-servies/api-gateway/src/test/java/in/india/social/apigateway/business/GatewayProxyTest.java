package in.india.social.apigateway.business;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

class GatewayProxyTest {
    @Test
    void routesAuthorizedPathWithoutDroppingQueryParameters() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GatewayProxy proxy = proxy(builder);
        server.expect(requestTo("http://content.local/api/v1/posts?limit=10"))
                .andRespond(withSuccess("{\"posts\":[]}", MediaType.APPLICATION_JSON));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/posts");
        request.setQueryString("limit=10");

        var response = proxy.forward(request, null);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("{\"posts\":[]}", new String(response.getBody()));
        server.verify();
    }

    @Test
    void routesSocialGraphSuggestionsAndPreservesCandidateIds() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GatewayProxy proxy = proxy(builder);
        server.expect(requestTo(
                        "http://graph.local/api/v1/social-graph/me/suggestions?candidateIds=6b313f0a0b44131f903f47fd"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        MockHttpServletRequest request = new MockHttpServletRequest(
                "GET", "/api/v1/social-graph/me/suggestions");
        request.setQueryString("candidateIds=6b313f0a0b44131f903f47fd");

        var response = proxy.forward(request, null);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("[]", new String(response.getBody()));
        server.verify();
    }

    @Test
    void routesCurrentUserSocialGraphSummary() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GatewayProxy proxy = proxy(builder);
        server.expect(requestTo("http://graph.local/api/v1/social-graph/me/summary"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        MockHttpServletRequest request = new MockHttpServletRequest(
                "GET", "/api/v1/social-graph/me/summary");

        var response = proxy.forward(request, null);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("{}", new String(response.getBody()));
        server.verify();
    }

    @Test
    void routesCurrentUserPostsToContentService() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GatewayProxy proxy = proxy(builder);
        server.expect(requestTo("http://content.local/api/v1/me/posts"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/me/posts");

        var response = proxy.forward(request, null);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("[]", new String(response.getBody()));
        server.verify();
    }

    @Test
    void refusesUnknownServiceRoutes() {
        GatewayProxy proxy = proxy(
                RestClient.builder());
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/untrusted/path");

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class, () -> proxy.forward(request, null));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    private GatewayProxy proxy(RestClient.Builder builder) {
        return new GatewayProxy(
                builder,
                "http://identity.local",
                "http://graph.local",
                "http://content.local",
                "http://media.local",
                "http://processing.local",
                "http://trust.local",
                "http://comment.local",
                "http://like.local",
                "http://share.local",
                "http://feed.local",
                "http://ranking.local",
                "http://search.local",
                "http://notification.local",
                "http://realtime.local",
                "http://messaging.local",
                "http://stories.local",
                "http://videos.local",
                "http://community.local",
                "http://hashtag.local");
    }
}
