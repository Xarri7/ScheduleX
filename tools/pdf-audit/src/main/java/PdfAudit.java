import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.text.*;
import org.apache.pdfbox.rendering.*;
import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;

public class PdfAudit extends PDFTextStripper {
    static PrintWriter report;
    public PdfAudit() throws IOException { setSortByPosition(true); }
    @Override protected void writeString(String text, List<TextPosition> p) throws IOException {
        if (!p.isEmpty()) {
            TextPosition first = p.get(0), last = p.get(p.size()-1);
            report.printf(Locale.ROOT, "%d | %.1f %.1f %.1f | %s%n",
                getCurrentPageNo(), first.getXDirAdj(), first.getYDirAdj(),
                last.getXDirAdj()+last.getWidthDirAdj(), text);
        }
    }
    public static void main(String[] args) throws Exception {
        report = new PrintWriter("build/coordinates.txt", "UTF-8");
        try(PDDocument document = PDDocument.load(new File(args[0]))) {
            System.out.println("PAGES " + document.getNumberOfPages());
            new PdfAudit().getText(document);
            report.close();
            File dir = new File("build/render"); dir.mkdirs();
            PDFRenderer renderer = new PDFRenderer(document);
            for(int i=0;i<document.getNumberOfPages();i++)
                ImageIO.write(renderer.renderImageWithDPI(i, 100), "png", new File(dir,"page-"+(i+1)+".png"));
        }
    }
}
