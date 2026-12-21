import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.text.*;
import org.apache.pdfbox.contentstream.PDFGraphicsStreamEngine;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.graphics.image.PDImage;
import java.awt.geom.Point2D;
import java.io.*;
import java.util.*;
public class GeometryFixture extends PDFGraphicsStreamEngine {
    static PrintWriter output;
    Point2D point = new Point2D.Float(), origin = point;
    List<String> pending = new ArrayList<>();
    GeometryFixture(PDPage page) { super(page); }
    void line(Point2D a, Point2D b) {
        pending.add(String.format(Locale.ROOT,"L\t%f\t%f\t%f\t%f",a.getX()-getPage().getCropBox().getLowerLeftX(),getPage().getCropBox().getUpperRightY()-a.getY(),
            b.getX()-getPage().getCropBox().getLowerLeftX(),getPage().getCropBox().getUpperRightY()-b.getY()));
    }
    public void moveTo(float x,float y) { point=new Point2D.Float(x,y);origin=point; }
    public void lineTo(float x,float y) { Point2D next=new Point2D.Float(x,y);line(point,next);point=next; }
    public void appendRectangle(Point2D a,Point2D b,Point2D c,Point2D d) {line(a,b);line(b,c);line(c,d);line(d,a);point=a;origin=a;}
    public Point2D getCurrentPoint(){return point;}
    public void curveTo(float a,float b,float c,float d,float x,float y){point=new Point2D.Float(x,y);}
    public void closePath(){line(point,origin);point=origin;}
    public void endPath(){pending.clear();}
    public void strokePath(){pending.forEach(output::println);pending.clear();}
    public void fillPath(int rule) throws IOException {
        int rgb=getGraphicsState().getNonStrokingColor().toRGB();
        if(((rgb>>16)&255)<128 && ((rgb>>8)&255)<128 && (rgb&255)<128) strokePath(); else pending.clear();
    }
    public void fillAndStrokePath(int rule){strokePath();}
    public void clip(int rule){}
    public void drawImage(PDImage image){}
    public void shadingFill(COSName name){}
    public static void main(String[] args) throws Exception {
        File out = new File("../../app/src/test/resources/college-2026-11-30.tsv");
        out.getParentFile().mkdirs();
        try(PDDocument doc=PDDocument.load(new File(args[0]));PrintWriter writer=new PrintWriter(out,"UTF-8")){
            output=writer;
            for(int i=0;i<doc.getNumberOfPages();i++){
                writer.println("PAGE");
                PDFTextStripper stripper=new PDFTextStripper(){
                    protected void processTextPosition(TextPosition t){
                        GeometryFixture.output.printf(Locale.ROOT,"G\t%f\t%f\t%f\t%s%n",t.getXDirAdj(),t.getYDirAdj(),t.getWidthDirAdj(),Base64.getEncoder().encodeToString(t.getUnicode().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                    }
                };
                stripper.setStartPage(i+1);stripper.setEndPage(i+1);stripper.getText(doc);
                new GeometryFixture(doc.getPage(i)).processPage(doc.getPage(i));
            }
        }
    }
}
