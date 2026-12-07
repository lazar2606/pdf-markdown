package ru.javacraft.pdfmarkdown;

import org.junit.jupiter.api.Test;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPathFactory;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.assertThat;

class PackagingDependenciesTest {
    /** Проверяет контракт Maven: провайдер нужен CLI, а API доступен потребителям библиотеки. */
    @Test void exposesSlf4jApiWithoutExportingTheCliProvider() throws Exception {
        var pom = DocumentBuilderFactory.newDefaultInstance().newDocumentBuilder().parse(Path.of("pom.xml").toFile());
        var xpath = XPathFactory.newDefaultInstance().newXPath();
        String slf4j = "/project/dependencies/dependency[groupId='org.slf4j']";
        String simple = slf4j + "[artifactId='slf4j-simple']";
        String api = slf4j + "[artifactId='slf4j-api']";
        assertThat(xpath.evaluate(simple + "/optional", pom)).as("CLI provider must not propagate").isEqualTo("true");
        assertThat(xpath.evaluate(simple + "/scope", pom)).isEqualTo("runtime");
        assertThat(xpath.evaluate(api + "/version", pom)).isNotBlank().isEqualTo(xpath.evaluate(simple + "/version", pom));
        assertThat(xpath.evaluate(api + "/optional", pom)).isNotEqualTo("true");
    }
}
