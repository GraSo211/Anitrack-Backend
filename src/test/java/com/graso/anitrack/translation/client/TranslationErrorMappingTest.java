package com.graso.anitrack.translation.client;

import com.graso.anitrack.translation.client.TranslationProviderException.Reason;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TranslationErrorMappingTest {

    @Test
    void azureFreeQuotaExceededIsQuota() {
        String body = "{\"error\":{\"code\":403001,\"message\":\"The operation isn't allowed because the subscription has exceeded its free quota.\"}}";

        assertThat(AzureTranslatorClient.toProviderException(403, body, null).getReason()).isEqualTo(Reason.QUOTA_EXCEEDED);
    }

    @Test
    void azureOtherForbiddenOrUnauthorizedIsInvalidKey() {
        assertThat(AzureTranslatorClient.toProviderException(403, "{\"error\":{\"code\":403000}}", null).getReason())
                .isEqualTo(Reason.INVALID_KEY);
        assertThat(AzureTranslatorClient.toProviderException(401, "{\"error\":{\"code\":401000}}", null).getReason())
                .isEqualTo(Reason.INVALID_KEY);
    }

    @Test
    void azureTooManyRequestsIsRateLimited() {
        assertThat(AzureTranslatorClient.toProviderException(429, "{\"error\":{\"code\":429000}}", null).getReason())
                .isEqualTo(Reason.RATE_LIMITED);
    }

    @Test
    void azureServerErrorWithoutBodyIsOther() {
        assertThat(AzureTranslatorClient.toProviderException(500, null, null).getReason()).isEqualTo(Reason.OTHER);
    }

    @Test
    void deepLStatusesKeepTheirMeaning() {
        assertThat(DeepLClient.toProviderException(456, null).getReason()).isEqualTo(Reason.QUOTA_EXCEEDED);
        assertThat(DeepLClient.toProviderException(403, null).getReason()).isEqualTo(Reason.INVALID_KEY);
        assertThat(DeepLClient.toProviderException(429, null).getReason()).isEqualTo(Reason.RATE_LIMITED);
        assertThat(DeepLClient.toProviderException(500, null).getReason()).isEqualTo(Reason.OTHER);
    }
}
