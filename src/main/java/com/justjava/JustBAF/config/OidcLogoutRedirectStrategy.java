package com.justjava.justbaf.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.web.util.HtmlUtils;

import java.io.IOException;

/** Complete the local POST before navigating to the provider, keeping CSP form-action 'self'. */
final class OidcLogoutRedirectStrategy extends DefaultRedirectStrategy {
    @Override
    public void sendRedirect(HttpServletRequest request, HttpServletResponse response, String url) throws IOException {
        // Spring falls back to the application root when there is no OIDC end-session endpoint.
        if (url.startsWith("/")) {
            super.sendRedirect(request, response, url);
            return;
        }

        // Only Spring's OIDC handler supplies this URL. It contains the user's ID token hint.
        String target = HtmlUtils.htmlEscape(url);
        response.setContentType("text/html;charset=UTF-8");
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Referrer-Policy", "no-referrer");
        response.getWriter().write("""
                <!doctype html>
                <html lang="en">
                <head>
                  <meta charset="utf-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1">
                  <meta http-equiv="refresh" content="0;url=%1$s">
                  <title>Signing out of JustBAF</title>
                </head>
                <body><main>
                  <h1>Signing out of JustBAF</h1>
                  <p>If you are not redirected, <a href="%1$s">continue signing out</a>.</p>
                </main></body>
                </html>
                """.formatted(target));
    }
}
