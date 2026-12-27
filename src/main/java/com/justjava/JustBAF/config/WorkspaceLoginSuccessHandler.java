package com.justjava.justbaf.config;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import java.io.IOException;
import java.net.URI;

/** Administrative entry does not require selecting a business workspace first. */
public final class WorkspaceLoginSuccessHandler implements AuthenticationSuccessHandler {
    private boolean relativeAdministration(String path,String context) {return path!=null && path.matches(java.util.regex.Pattern.quote(context)+"/administration/tenants/[a-fA-F0-9-]{36}/manage");}
    @Override public void onAuthenticationSuccess(HttpServletRequest request,HttpServletResponse response,Authentication authentication)
            throws IOException,ServletException {
        var cache=new HttpSessionRequestCache();var saved=cache.getRequest(request,response);
        Object fresh=request.getSession().getAttribute("administrativeFreshReturn");request.getSession().removeAttribute("administrativeFreshReturn");
        if(fresh instanceof String destination && (destination.equals("/administration")||destination.equals("/onboarding")||destination.equals("/platform/setup")||destination.equals("/platform/tenants")
            ||destination.matches("/administration/tenants/[a-fA-F0-9-]{36}/manage"))) {
            cache.removeRequest(request,response);response.sendRedirect(request.getContextPath()+destination);return;
        }
        if (saved!=null && "GET".equals(saved.getMethod())) {
            URI uri=URI.create(saved.getRedirectUrl());String path=uri.getRawPath();String context=request.getContextPath();
            if ((context+"/onboarding").equals(path) || relativeAdministration(path,context) || (context+"/platform/setup").equals(path) || (context+"/administration").equals(path)) {
                cache.removeRequest(request,response);response.sendRedirect(path);return;
            }
            String relative=path!=null && path.startsWith(context)?path.substring(context.length()):"";
            if (relative.equals("/platform/tenants") || relative.equals("/platform/tenants/new")
                    || relative.matches("/platform/tenants/[a-fA-F0-9-]{36}")) {
                cache.removeRequest(request,response);
                response.sendRedirect(path+(uri.getRawQuery()==null?"":"?"+uri.getRawQuery()));return;
            }
            if (path!=null && (path.startsWith(context+"/workspace/") || path.startsWith(context+"/admin/")) && !path.contains("\\"))
                request.getSession().setAttribute("returnTo",path.substring(context.length())+(uri.getRawQuery()==null?"":"?"+uri.getRawQuery()));
        }
        cache.removeRequest(request,response);response.sendRedirect(request.getContextPath()+"/dashboard");
    }
}
