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

    private final String xsdPath;

    public AplicMtXsdValidator() {
        this(XSD_PATH);
    }

    public AplicMtXsdValidator(String xsdPath) {
        this.xsdPath = xsdPath;
    }

    /**
     * Valida o XML contra o XSD oficial do APLIC TCE-MT em modo estrito (sem fail-open).
     * Lança {@link XsdValidationException} se o XSD estiver ausente ou o XML for inválido.
     */
    public void validar(byte[] xmlBytes) {
        InputStream xsdStream = getClass().getResourceAsStream(xsdPath);
        if (xsdStream == null) {
            throw new XsdValidationException(
                    "XSD obrigatório do APLIC TCE-MT não encontrado no classpath: " + xsdPath
                    + ". Consulte docs/APLIC_XSD_HOMOLOGACAO.md.", null);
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
