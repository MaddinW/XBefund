# Lizenzen der Komponenten Dritter

XBefund selbst steht unter der [Apache License 2.0](LICENSE). Die Auslieferung enthält zusätzlich die
folgenden Komponenten. Die Lizenztexte liegen im Ordner `licenses`; weitere Copyright-Hinweise stehen
in den JAR-Dateien (`META-INF`).

## Prüfregeln, Validator, Schriften, Laufzeit

| Komponente | Lizenz | Quelle |
|---|---|---|
| KoSIT Validator (`libs/kosit-validator-standalone.jar`) | Apache-2.0 | https://github.com/itplr-kosit/validator |
| Prüfkonfiguration XRechnung (`config/xrechnung`), unverändert | Apache-2.0 | https://github.com/itplr-kosit/validator-configuration-xrechnung |
| Schematron-Regeln XRechnung (in der Prüfkonfiguration) | Apache-2.0 | https://github.com/itplr-kosit/xrechnung-schematron |
| Schematron-Regeln EN 16931 (in der Prüfkonfiguration und in Mustang) | EUPL-1.2 | https://github.com/ConnectingEurope/eInvoicing-EN16931 |
| UBL-2.1-Schemas (in der Prüfkonfiguration) | OASIS, Copyright-Hinweis in den Dateien | https://docs.oasis-open.org/ubl/UBL-2.1.html |
| CII-D16B-Schemas (in der Prüfkonfiguration) | UN/CEFACT, Copyright-Hinweis in den Dateien | https://unece.org/trade/uncefact |
| Noto Sans 2.015 (Regular, Bold) | SIL Open Font License 1.1 | https://github.com/notofonts/latin-greek-cyrillic |
| Java-Laufzeit (Eclipse Temurin 21, nur in der Auslieferung) | GPL-2.0 mit Classpath Exception; Texte in `runtime/legal` bzw. im Runtime-Bundle | https://github.com/adoptium/jdk21u |

Der KoSIT Validator bündelt u. a. Saxon-HE (MPL-2.0), JAXB und Jakarta Activation (EDL-1.0), SLF4J (MIT),
Commons IO, Commons Lang, Jansi und XML Resolver (Apache-2.0).

Der Quelltext der Komponenten unter MPL-2.0 ist unverändert verfügbar: Saxon-HE unter
https://github.com/Saxonica/Saxon-HE, veraPDF unter https://github.com/veraPDF, Rhino unter
https://github.com/mozilla/rhino. veraPDF ist wahlweise unter GPL-3.0 oder MPL-2.0 lizenziert; XBefund nutzt
es unter der MPL-2.0.

## Java-Bibliotheken

Stand: XBefund 1.3.0. Nach Updates neu ermitteln mit
`mvn org.codehaus.mojo:license-maven-plugin:2.4.0:add-third-party -Dlicense.excludedScopes=test`.

| Bibliothek | Version | Lizenz |
|---|---|---|
| com.fasterxml.jackson.core:jackson-annotations | 2.23 | Apache-2.0 |
| com.fasterxml.jackson.core:jackson-core | 2.23.0 | Apache-2.0 |
| com.fasterxml.jackson.core:jackson-databind | 2.23.0 | Apache-2.0 |
| com.google.code.findbugs:jsr305 | 3.0.2 | Apache-2.0 |
| com.helger.cii:ph-cii-d16b | 3.1.0 | Apache-2.0 |
| com.helger.commons:ph-commons | 11.2.6 | Apache-2.0 |
| com.helger.commons:ph-datetime | 11.2.6 | Apache-2.0 |
| com.helger.commons:ph-jaxb | 11.2.6 | Apache-2.0 |
| com.helger.commons:ph-jaxb-adapter | 11.1.11 | Apache-2.0 |
| com.helger.commons:ph-xml | 11.2.6 | Apache-2.0 |
| com.helger.schematron:ph-schematron-api | 8.0.6 | Apache-2.0 |
| com.helger.schematron:ph-schematron-xslt | 8.0.6 | Apache-2.0 |
| com.helger.ubl:ph-ubl21 | 9.0.3 | Apache-2.0 |
| com.helger.ubl:ph-ubl22 | 9.0.3 | Apache-2.0 |
| com.helger.ubl:ph-ubl23 | 9.0.3 | Apache-2.0 |
| com.helger.ubl:ph-ubl24 | 9.0.3 | Apache-2.0 |
| com.helger.xsd:ph-xsds-ccts-cct-schemamodule | 3.0.0 | Apache-2.0 |
| com.helger.xsd:ph-xsds-xades132 | 3.0.0 | Apache-2.0 |
| com.helger.xsd:ph-xsds-xades141 | 3.0.0 | Apache-2.0 |
| com.helger.xsd:ph-xsds-xml | 3.0.0 | Apache-2.0 |
| com.helger.xsd:ph-xsds-xmldsig | 3.0.0 | Apache-2.0 |
| com.helger.xsd:ph-xsds-xmldsig11 | 3.0.0 | Apache-2.0 |
| com.helger:en16931-cii2ubl | 2.3.1 | Apache-2.0 |
| com.sun.istack:istack-commons-runtime | 4.1.1 | EDL-1.0 (BSD-3-Clause) |
| commons-io:commons-io | 2.22.0 | Apache-2.0 |
| commons-logging:commons-logging | 1.3.0 | Apache-2.0 |
| jakarta.activation:jakarta.activation-api | 2.1.4 | EDL-1.0 (BSD-3-Clause) |
| jakarta.xml.bind:jakarta.xml.bind-api | 4.0.5 | EDL-1.0 (BSD-3-Clause) |
| net.java.dev.stax-utils:stax-utils | 20070216 | BSD-3-Clause |
| net.sf.saxon:Saxon-HE | 12.10 | MPL-2.0 |
| org.apache.pdfbox:fontbox | 3.0.8 | Apache-2.0 |
| org.apache.pdfbox:pdfbox | 3.0.8 | Apache-2.0 |
| org.apache.pdfbox:pdfbox-io | 3.0.8 | Apache-2.0 |
| org.apache.pdfbox:preflight | 3.0.8 | Apache-2.0 |
| org.apache.pdfbox:xmpbox | 3.0.8 | Apache-2.0 |
| org.apache.xmlgraphics:batik-anim | 1.20 | Apache-2.0 |
| org.apache.xmlgraphics:batik-awt-util | 1.20 | Apache-2.0 |
| org.apache.xmlgraphics:batik-bridge | 1.20 | Apache-2.0 |
| org.apache.xmlgraphics:batik-codec | 1.20 | Apache-2.0 |
| org.apache.xmlgraphics:batik-constants | 1.20 | Apache-2.0 |
| org.apache.xmlgraphics:batik-css | 1.20 | Apache-2.0 |
| org.apache.xmlgraphics:batik-dom | 1.20 | Apache-2.0 |
| org.apache.xmlgraphics:batik-ext | 1.20 | Apache-2.0 |
| org.apache.xmlgraphics:batik-extension | 1.20 | Apache-2.0 |
| org.apache.xmlgraphics:batik-gvt | 1.20 | Apache-2.0 |
| org.apache.xmlgraphics:batik-i18n | 1.20 | Apache-2.0 |
| org.apache.xmlgraphics:batik-parser | 1.20 | Apache-2.0 |
| org.apache.xmlgraphics:batik-script | 1.20 | Apache-2.0 |
| org.apache.xmlgraphics:batik-shared-resources | 1.20 | Apache-2.0 |
| org.apache.xmlgraphics:batik-svg-dom | 1.20 | Apache-2.0 |
| org.apache.xmlgraphics:batik-svggen | 1.20 | Apache-2.0 |
| org.apache.xmlgraphics:batik-transcoder | 1.20 | Apache-2.0 |
| org.apache.xmlgraphics:batik-util | 1.20 | Apache-2.0 |
| org.apache.xmlgraphics:batik-xml | 1.20 | Apache-2.0 |
| org.apache.xmlgraphics:fop-core | 2.12 | Apache-2.0 |
| org.apache.xmlgraphics:fop-events | 2.12 | Apache-2.0 |
| org.apache.xmlgraphics:fop-util | 2.12 | Apache-2.0 |
| org.apache.xmlgraphics:xmlgraphics-commons | 2.12 | Apache-2.0 |
| org.dom4j:dom4j | 2.2.0 | dom4j-Lizenz (BSD-Stil) |
| org.eclipse.angus:angus-activation | 2.0.0 | EDL-1.0 (BSD-3-Clause) |
| org.glassfish.jaxb:jaxb-core | 4.0.2 | EDL-1.0 (BSD-3-Clause) |
| org.glassfish.jaxb:jaxb-runtime | 4.0.2 | EDL-1.0 (BSD-3-Clause) |
| org.glassfish.jaxb:txw2 | 4.0.2 | EDL-1.0 (BSD-3-Clause) |
| org.mozilla:rhino | 1.7.15.1 | MPL-2.0 |
| org.mustangproject:library | 2.27.0 | Apache-2.0 |
| org.mustangproject:validator | 2.27.0 | Apache-2.0 |
| org.slf4j:slf4j-api | 2.0.18 | MIT |
| org.slf4j:slf4j-nop | 2.0.18 | MIT |
| org.verapdf:core-jakarta | 1.30.4 | MPL-2.0 (gewählt; alternativ GPL-3.0) |
| org.verapdf:feature-reporting-jakarta | 1.30.4 | MPL-2.0 (gewählt; alternativ GPL-3.0) |
| org.verapdf:metadata-fixer-jakarta | 1.30.4 | MPL-2.0 (gewählt; alternativ GPL-3.0) |
| org.verapdf:parser | 1.30.4 | MPL-2.0 (gewählt; alternativ GPL-3.0) |
| org.verapdf:pdf-model | 1.30.4 | MPL-2.0 (gewählt; alternativ GPL-3.0) |
| org.verapdf:validation-model-jakarta | 1.30.4 | MPL-2.0 (gewählt; alternativ GPL-3.0) |
| org.verapdf:verapdf-xmp-core-jakarta | 1.30.4 | BSD-3-Clause |
| org.xmlresolver:xmlresolver | 5.3.3 | Apache-2.0 |
| xml-apis:xml-apis-ext | 1.3.04 | Apache-2.0 |
