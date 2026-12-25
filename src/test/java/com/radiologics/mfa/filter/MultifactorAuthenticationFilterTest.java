package com.radiologics.mfa.filter;

import com.radiologics.mfa.entities.MultifactorEntity;
import com.radiologics.mfa.preference.MFAPreferences;
import com.radiologics.mfa.services.MultifactorAuthenticationService;
import com.radiologics.mfa.strategy.MFAStrategyI;
import com.radiologics.mfa.utils.MFAConstants;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.nrg.xdat.services.AliasTokenService;
import org.nrg.xft.security.UserI;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Which requests get through while a logged-in user still has to enter their MFA code.
 */
public class MultifactorAuthenticationFilterTest {
    private static final String VERIFY_PAGE = "/app/template/MfaEmailVerify.vm";

    private final MultifactorAuthenticationService service = mock(MultifactorAuthenticationService.class);

    private MultifactorAuthenticationFilter filter;

    @Before
    public void setUp() throws Exception {
        final UserI user = mock(UserI.class);
        when(user.getUsername()).thenReturn("user");
        when(user.getLogin()).thenReturn("user");
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(user, null));

        final MFAStrategyI strategy = mock(MFAStrategyI.class);
        when(strategy.getVerificationTemplatePath()).thenReturn(VERIFY_PAGE);
        when(service.isMFARequired("user")).thenReturn(true);
        when(service.getMultifactorAuth("user")).thenReturn(new MultifactorEntity());
        when(service.getPreferredMFAStrategy("user")).thenReturn(strategy);

        filter = new MultifactorAuthenticationFilter(service, mock(MFAPreferences.class), mock(AliasTokenService.class), "/error");
    }

    @After
    public void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    public void staticFilesAreAllowed() throws Exception {
        assertAllowed("GET", "", "/scripts/globals.js", null);
        assertAllowed("GET", "", "/style/app.css", null);
        assertAllowed("GET", "", "/images/logo.png", null);
        assertAllowed("GET", "", "/themes/custom/theme.css", null);
        assertAllowed("GET", "/xnat", "/scripts/globals.js", null);
    }

    @Test
    public void verificationPageAndCallsAreAllowed() throws Exception {
        assertAllowed("GET", "", "/app", "/template/MfaEmailVerify.vm");
        assertAllowed("POST", "", "/xapi", "/mfa/verify");
    }

    @Test
    public void pagesAndApisAreBlocked() throws Exception {
        assertBlocked("GET", "", "/", null);
        assertBlocked("GET", "", "/app", "/template/Index.vm");
        assertBlocked("GET", "", "/data", "/projects");
        assertBlocked("GET", "", "/xapi", "/users");
        assertBlocked("GET", "/xnat", "/data", "/projects");
    }

    @Test
    public void apiPathsNamedLikeStaticFoldersAreBlocked() throws Exception {
        assertBlocked("GET", "", "/xapi", "/themes/custom");
        assertBlocked("GET", "", "/data", "/scripts/globals.js");
        assertBlocked("GET", "", "/data", "/projects/images/style/");
        assertBlocked("GET", "/scripts", "/data", "/projects");
        assertBlocked("GET", "", "/scriptsother/file", null);
    }

    @Test
    public void onlyGetIsAllowedForStaticFiles() throws Exception {
        assertBlocked("POST", "", "/scripts/globals.js", null);
        assertBlocked("PUT", "", "/themes/custom/theme.css", null);
        assertBlocked("DELETE", "", "/images/logo.png", null);
    }

    private void assertAllowed(final String method, final String context, final String servlet, final String pathInfo) throws Exception {
        final MockFilterChain         chain    = new MockFilterChain();
        final MockHttpServletResponse response = send(method, context, servlet, pathInfo, chain);
        assertNotNull(method + " " + servlet + " should pass", chain.getRequest());
        assertNull(response.getRedirectedUrl());
    }

    private void assertBlocked(final String method, final String context, final String servlet, final String pathInfo) throws Exception {
        final MockFilterChain         chain    = new MockFilterChain();
        final MockHttpServletResponse response = send(method, context, servlet, pathInfo, chain);
        assertNull(method + " " + servlet + " should be blocked", chain.getRequest());
        assertEquals(VERIFY_PAGE, response.getRedirectedUrl());
    }

    private MockHttpServletResponse send(final String method, final String context, final String servlet, final String pathInfo, final MockFilterChain chain) throws Exception {
        final MockHttpServletRequest request = new MockHttpServletRequest(method, context + servlet + (pathInfo == null ? "" : pathInfo));
        request.setContextPath(context);
        request.setServletPath(servlet);
        request.setPathInfo(pathInfo);
        request.getSession().setAttribute(MFAConstants.MFA_TOKEN_SENT, true);
        final MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain);
        return response;
    }
}
