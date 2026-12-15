package org.ecopiensa.ecooffice

import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Document
import org.xml.sax.SAXException

// OOXML parts never need a DTD. Reject declarations before parsing, including
// UTF-16/32 representations; retain an entity resolver that fails closed.
internal fun parseOfficeXml(bytes:ByteArray):Document {
    require(bytes.size<=16*1024*1024) {"XML demasiado grande"}
    val normalized=String(bytes,Charsets.ISO_8859_1).replace("\u0000","")
    require(!normalized.contains("<!DOCTYPE",true)&&!normalized.contains("<!ENTITY",true)) {"DTD y entidades externas no permitidas"}
    val factory=DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware=true
        for(feature in listOf("http://xml.org/sax/features/external-general-entities","http://xml.org/sax/features/external-parameter-entities","http://apache.org/xml/features/disallow-doctype-decl")){
            try {setFeature(feature,feature.endsWith("disallow-doctype-decl"))}
            catch(_:javax.xml.parsers.ParserConfigurationException){ /* Android DOM may not implement this feature; declarations are rejected above. */ }
        }
    }
    return factory.newDocumentBuilder().apply {
        setEntityResolver { _,_ -> throw SAXException("Resolución externa prohibida") }
    }.parse(bytes.inputStream()).also { require(it.doctype==null) {"DTD no permitido"} }
}
