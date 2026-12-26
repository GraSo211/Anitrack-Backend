package com.graso.anitrack.user.service;

import com.graso.anitrack.game.GameIntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class AuthServiceLogTest extends GameIntegrationTest {

    @Autowired AuthService service;

    @Test
    void neverLogsWhatIsNeededToStealASession(CapturedOutput output) {
        String url = service.generateAuthorizationUrl();
        String challenge = url.replaceAll(".*code_challenge=([^&]+).*", "$1");
        assertThat(output.getAll()).doesNotContain(challenge);
    }
}
