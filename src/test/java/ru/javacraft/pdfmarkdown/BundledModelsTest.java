package ru.javacraft.pdfmarkdown;

import org.junit.jupiter.api.Test;
import ru.javacraft.pdfmarkdown.ocr.BundledModels;
import java.security.MessageDigest;
import java.util.HexFormat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BundledModelsTest {
    /** Проверяет поставку фиксированных русской и английской моделей без сети. */
    @Test void readsVerifiedModelsFromClasspath() throws Exception {
        assertThat(checksum(BundledModels.read("eng"))).isEqualTo("7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2");
        assertThat(checksum(BundledModels.read("rus"))).isEqualTo("e16e5e036cce1d9ec2b00063cf8b54472625b9e14d893a169e2b0dedeb4df225");
    }

    /** Не допускает чтения произвольных ресурсов через имя языка. */
    @Test void rejectsUnknownResource() {
        assertThatThrownBy(() -> BundledModels.read("../LICENSE")).isInstanceOf(ConversionException.class);
    }

    /** Считает SHA-256 упакованной модели для воспроизводимой проверки ресурсов. */
    private String checksum(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }
}
