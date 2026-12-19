package com.justjava.justbaf.repository.application;

import com.justjava.justbaf.repository.api.ModelInspection;
import org.springframework.stereotype.Service;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;

/** Deliberately small initial profile. Unknown executable content fails closed. */
@Service
public class SecureBpmnInspector implements com.justjava.justbaf.repository.api.ModelInspector {
    private static final String BPMN = "http://www.omg.org/spec/BPMN/20100524/MODEL";
    private static final String FLOWABLE = "http://flowable.org/bpmn";
    private static final Set<String> ELEMENTS = Set.of("definitions", "process", "startEvent", "endEvent",
            "userTask", "serviceTask", "exclusiveGateway", "parallelGateway", "sequenceFlow",
            "incoming", "outgoing", "documentation", "extensionElements", "conditionExpression");
    private static final Set<String> DRAWING = Set.of("http://www.omg.org/spec/BPMN/20100524/DI",
            "http://www.omg.org/spec/DD/20100524/DC", "http://www.omg.org/spec/DD/20100524/DI");

    public ModelInspection inspect(byte[] xml) {
        if (xml == null || xml.length == 0 || xml.length > 1_048_576)
            throw new IllegalArgumentException("BPMN must contain between 1 byte and 1 MiB");
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            var builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new org.xml.sax.helpers.DefaultHandler() {
                @Override public void fatalError(org.xml.sax.SAXParseException error) throws org.xml.sax.SAXException {
                    throw error;
                }
            });
            var document = builder.parse(new ByteArrayInputStream(xml));
            var root = document.getDocumentElement();
            if (!BPMN.equals(root.getNamespaceURI()) || !"definitions".equals(root.getLocalName()))
                throw new IllegalArgumentException("Expected BPMN definitions");
            var processes = document.getElementsByTagNameNS(BPMN, "process");
            if (processes.getLength() != 1) throw new IllegalArgumentException("One process per artifact is required");
            var activities = new ArrayList<ModelInspection.Activity>();
            var ids = new HashSet<String>();
            var all = document.getElementsByTagName("*");
            if (all.getLength() > 10_000) throw new IllegalArgumentException("Model is too complex");
            for (int i = 0; i < all.getLength(); i++) {
                Element element = (Element) all.item(i);
                validateElement(element);
                if (BPMN.equals(element.getNamespaceURI()) && element.hasAttribute("id")) {
                    String id = element.getAttribute("id");
                    if (!id.matches("[A-Za-z_][A-Za-z0-9_.-]{0,127}") || !ids.add(id))
                        throw new IllegalArgumentException("Activity identifiers must be unique and stable");
                    if (Set.of("userTask", "serviceTask", "startEvent", "endEvent").contains(element.getLocalName()))
                        activities.add(new ModelInspection.Activity(id, element.getLocalName(), element.getAttribute("name")));
                }
            }
            Element process = (Element) processes.item(0);
            if (process.getAttribute("id").isBlank()) throw new IllegalArgumentException("Process ID is required");
            return new ModelInspection(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(xml)),
                    process.getAttribute("id"), activities);
        } catch (IllegalArgumentException error) {
            throw error;
        } catch (Exception error) {
            throw new IllegalArgumentException("BPMN is invalid or contains prohibited XML content");
        }
    }

    private void validateElement(Element element) {
        String ns = element.getNamespaceURI();
        String kind = element.getLocalName();
        if (!BPMN.equals(ns) || !ELEMENTS.contains(kind)) {
            if (!DRAWING.contains(ns)) throw new IllegalArgumentException("Unsupported model element: " + kind);
        }
        var attributes = element.getAttributes();
        for (int i = 0; i < attributes.getLength(); i++) {
            Node attribute = attributes.item(i);
            String value = attribute.getNodeValue();
            if (FLOWABLE.equals(attribute.getNamespaceURI()))
                throw new IllegalArgumentException("Imported executable hooks must be configured through managed bindings");
            String attributeNamespace = attribute.getNamespaceURI();
            if (attributeNamespace != null && !XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals(attributeNamespace)
                    && !(XMLConstants.W3C_XML_SCHEMA_INSTANCE_NS_URI.equals(attributeNamespace)
                    && "type".equals(attribute.getLocalName()) && "conditionExpression".equals(kind)))
                throw new IllegalArgumentException("Unsupported namespaced model attribute");
            if ((value.contains("${") || value.contains("#{")) && !XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals(attribute.getNamespaceURI()))
                throw new IllegalArgumentException("Executable attribute expressions are prohibited");
        }
        if ("conditionExpression".equals(kind)) {
            // Initial profile permits only a typed boolean routing variable, not arbitrary EL.
            if (!element.getTextContent().strip().matches("\\$\\{[a-zA-Z_][a-zA-Z0-9_]{0,63}\\}"))
                throw new IllegalArgumentException("Conditions must reference a declared boolean routing variable");
        }
    }
}
