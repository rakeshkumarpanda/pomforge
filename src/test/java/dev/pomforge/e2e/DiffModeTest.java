package dev.pomforge.e2e;

import dev.pomforge.capture.BrowserSession;
import dev.pomforge.capture.CaptureOptions;
import dev.pomforge.capture.PageCapturer;
import dev.pomforge.maintain.DiffChecker;
import dev.pomforge.model.PageCapture;
import dev.pomforge.model.TargetLanguage;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Diff mode finds broken locators in an existing page object and proposes validated fixes. */
@Tag("browser")
class DiffModeTest {

    @Test
    void findsBrokenLocatorsAndProposesFixes() throws Exception {
        try (FixtureServer server = new FixtureServer();
             BrowserSession session = BrowserSession.open(true, s -> { })) {
            PageCapturer capturer = new PageCapturer(session.browser(), s -> { });
            CaptureOptions o = new CaptureOptions();
            o.url = server.url("login.html");
            o.captureStates = false;
            PageCapture capture = capturer.capture(o);
            String source = """
                    this.usernameField = page.getByLabel("Username");
                    this.loginBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Log in"));
                    """;
            DiffChecker.Result r = DiffChecker.check(capturer.page(), capture, source, TargetLanguage.JAVA, "page");
            capturer.close();

            assertEquals(2, r.findings.size());
            assertTrue(r.findings.get(0).ok, "username locator still works");
            DiffChecker.Finding broken = r.findings.get(1);
            assertFalse(broken.ok);
            assertEquals(0, broken.count);
            assertNotNull(broken.proposal, "a validated replacement is proposed: " + broken.note);
            assertFalse(r.fixedSource.contains("Log in"));
            assertTrue(r.fixedSource.contains("login-submit") || r.fixedSource.contains("Sign in"), r.fixedSource);
            assertTrue(r.report.contains("Username"));
        }
    }
}
