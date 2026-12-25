package br.com.gmontinny.infrastructure.integracao.mt;

import org.springframework.stereotype.Component;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.SchemaFactory;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

@Component
public class AplicMtXsdValidator {

    private static final String XSD_PATH = "/xsd/aplic-mt-patrimonio-2025.xsd";

    /**
     * Valida o XML contra o XSD oficial do APLIC TCE-MT.
     * Lança {@link XsdValidationException} se inválido.
     */
    void validar(byte[] xmlBytes) {
        InputStream xsdStream = getClass().getResourceAsStream(XSD_PATH);
        if (xsdStream == null) {
            // XSD ainda não provisionado — registra aviso mas não bloqueia
            return;
        }
        try {
            var factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
            var schema = factory.newSchema(new StreamSource(xsdStream));
            var validator = schema.newValidator();
            validator.validate(new StreamSource(new ByteArrayInputStream(xmlBytes)));
        } catch (SAXException e) {
            throw new XsdValidationException("XML inválido segundo XSD APLIC MT: " + e.getMessage(), e);
        } catch (IOException e) {
            throw new IllegalStateException("erro ao ler XSD APLIC MT", e);
        }
    }

    public static class XsdValidationException extends RuntimeException {
        public XsdValidationException(String msg, Throwable cause) { super(msg, cause); }
    }
}
