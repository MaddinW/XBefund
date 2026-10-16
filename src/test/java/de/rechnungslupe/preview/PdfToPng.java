package de.rechnungslupe.preview;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

import javax.imageio.ImageIO;
import java.io.File;

/** Entwicklungshilfe: rendert Seiten einer PDF als PNG. Aufruf: PdfToPng datei.pdf ausgabe-präfix [dpi]. */
public final class PdfToPng {

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("--fop-config")) {
            System.out.println(PreviewPdf.fopConfig());
            return;
        }
        float dpi = args.length > 2 ? Float.parseFloat(args[2]) : 80f;
        try (PDDocument doc = Loader.loadPDF(new File(args[0]))) {
            PDFRenderer renderer = new PDFRenderer(doc);
            System.out.println("Seiten: " + doc.getNumberOfPages());
            for (int i = 0; i < doc.getNumberOfPages(); i++) {
                File png = new File(args[1] + "-" + (i + 1) + ".png");
                ImageIO.write(renderer.renderImageWithDPI(i, dpi, ImageType.RGB), "png", png);
                System.out.println(png);
            }
        }
    }
}
