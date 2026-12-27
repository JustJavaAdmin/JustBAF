package com.justjava.justbaf.config;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
/** Preserve normal nonce/state/PKCE and ask the configured IdP to authenticate again. */
public final class AdministrativeStepUpResolver implements OAuth2AuthorizationRequestResolver {
 private final OAuth2AuthorizationRequestResolver delegate;
 public AdministrativeStepUpResolver(OAuth2AuthorizationRequestResolver delegate) {this.delegate=delegate;}
 public OAuth2AuthorizationRequest resolve(HttpServletRequest request) {return fresh(request,delegate.resolve(request));}
 public OAuth2AuthorizationRequest resolve(HttpServletRequest request,String id) {return fresh(request,delegate.resolve(request,id));}
 private OAuth2AuthorizationRequest fresh(HttpServletRequest request,OAuth2AuthorizationRequest original) {
  if(original==null||!"true".equals(request.getParameter("fresh")))return original;
  return OAuth2AuthorizationRequest.from(original).additionalParameters(p -> {p.put("prompt","login");p.put("max_age",0);}).build();
 }
}
