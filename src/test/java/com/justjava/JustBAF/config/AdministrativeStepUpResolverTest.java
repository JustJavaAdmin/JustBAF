package com.justjava.justbaf.config;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;
class AdministrativeStepUpResolverTest {
 @Test void freshAuthenticationPreservesPkceStateAndNonce() {
  var delegate=mock(OAuth2AuthorizationRequestResolver.class);var request=new MockHttpServletRequest();request.setParameter("fresh","true");
  var original=OAuth2AuthorizationRequest.authorizationCode().authorizationUri("https://issuer.invalid/auth").clientId("app").redirectUri("https://app.invalid/callback").state("state")
   .additionalParameters(p -> {p.put("nonce","nonce");p.put("code_challenge","challenge");}).attributes(p -> p.put("code_verifier","verifier")).build();
  when(delegate.resolve(request)).thenReturn(original);var result=new AdministrativeStepUpResolver(delegate).resolve(request);
  assertThat(result.getState()).isEqualTo("state");assertThat(result.getAttribute("code_verifier").toString()).isEqualTo("verifier");
  assertThat(result.getAdditionalParameters()).containsEntry("prompt","login").containsEntry("max_age",0).containsEntry("nonce","nonce").containsEntry("code_challenge","challenge");
 }
 @Test void ordinaryAuthenticationIsUnchanged() {
  var delegate=mock(OAuth2AuthorizationRequestResolver.class);var request=new MockHttpServletRequest();when(delegate.resolve(request)).thenReturn(null);
  assertThat(new AdministrativeStepUpResolver(delegate).resolve(request)).isNull();
 }
}
