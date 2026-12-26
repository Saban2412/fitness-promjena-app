package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.model.Measurements;
import ba.fitnesspromjena.core.model.ProgressReport;
import ba.fitnesspromjena.core.model.WorkoutStatus;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

final class ProgressPdf {
    private static final int INK=0x132022, GREEN=0x176749, LIME=0xB9FF39, WHITE=0xFFFFFF,
            PALE=0xEFF5F1, LINE=0xDAE4DF, MUTED=0x506365;
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd.MM.yyyy.");
    private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("dd.MM.yyyy.  HH:mm");
    private static final float H=PDRectangle.A4.getHeight();
    private final PDDocument doc;
    private final ProgressReport data;
    private final PDFont normal, bold;
    private PDPageContentStream pen;
    private float y;

    private ProgressPdf(PDDocument doc, ProgressReport data) throws IOException {
        this.doc=doc;
        this.data=data;
        normal=font("Regular");
        bold=font("Bold");
    }

    private PDFont font(String style) throws IOException {
        try (var in=ProgressPdf.class.getResourceAsStream("/report/OpenSans-"+style+".ttf")) {
            if (in==null) throw new IOException("Missing report font");
            return PDType0Font.load(doc,in,true);
        }
    }

    static byte[] render(ProgressReport report) throws IOException {
        try (var doc=new PDDocument(); var bytes=new ByteArrayOutputStream()) {
            var renderer=new ProgressPdf(doc,report);
            doc.getDocumentInformation().setTitle("Fitness Promjena | Izvještaj o napretku");
            try {
                renderer.summary();
                if (!report.empty()) renderer.details();
            } finally {
                if (renderer.pen!=null) renderer.pen.close();
            }
            doc.save(bytes);
            return bytes.toByteArray();
        }
    }

    private void color(int rgb) throws IOException {
        pen.setNonStrokingColor((rgb>>16)/255f,((rgb>>8)&255)/255f,(rgb&255)/255f);
    }

    private void box(float x,float top,float width,float height,int rgb) throws IOException {
        color(rgb);
        pen.addRect(x,H-top-height,width,height);
        pen.fill();
    }

    private static float width(PDFont font,float size,String value) throws IOException {
        return font.getStringWidth(value)*size/1000;
    }

    private String clean(String value) throws IOException {
        StringBuilder result=new StringBuilder();
        for (int cp : value.replaceAll("\\p{C}|\\s+"," ").strip().codePoints().toArray()) {
            String letter=Character.toString(cp);
            try { normal.getStringWidth(letter); bold.getStringWidth(letter); result.append(letter); }
            catch (IllegalArgumentException unsupported) { result.append('?'); }
        }
        return result.toString();
    }

    private void text(float x,float top,float size,int rgb,boolean heavy,String value) throws IOException {
        color(rgb);
        pen.beginText();
        pen.setFont(heavy?bold:normal,size);
        pen.newLineAtOffset(x,H-top);
        pen.showText(value);
        pen.endText();
    }

    private void right(float x,float top,float size,int color,boolean heavy,String value) throws IOException {
        text(x-width(heavy?bold:normal,size,value),top,size,color,heavy,value);
    }

    private List<String> wrap(String raw, PDFont font, float size, float limit) throws IOException {
        String value=clean(raw);
        List<String> lines=new ArrayList<>();
        while(width(font,size,value)>limit) {
            int n=1;
            while(n<value.length() && width(font,size,value.substring(0,n+1))<=limit) n++;
            int space=value.lastIndexOf(' ',n);
            if(space>0) n=space;
            lines.add(value.substring(0,n));
            value=value.substring(n).stripLeading();
        }
        lines.add(value);
        return lines;
    }

    private void page() throws IOException {
        if(pen!=null) pen.close();
        var page=new PDPage(PDRectangle.A4);
        doc.addPage(page);
        pen=new PDPageContentStream(doc,page);
        box(0,0,596,62,INK);
        box(38,19,25,5,LIME);
        box(38,28,17,5,LIME);
        box(38,37,8,5,LIME);
        text(74,36,14,WHITE,true,"FITNESS");
        text(134,36,14,LIME,true,"PROMJENA");
        right(557,35,10,WHITE,true,DATE.format(data.from())+"  –  "+DATE.format(data.to()));
        box(38,791,519,1,LINE);
        text(38,811,8,MUTED,true,"FITNESS PROMJENA     /     IZVJEŠTAJ O NAPRETKU");
        right(557,811,9,GREEN,true,"STRANICA   "+doc.getNumberOfPages());
        y=88;
    }

    private static String num(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString().replace('.',',');
    }

    private void summary() throws IOException {
        page();
        text(38,103,25,INK,true,"Izvještaj o napretku");
        y=132;
        for(String s:wrap(data.client(),bold,15,518)) { text(38,y,15,GREEN,true,s); y+=19; }
        for(String s:wrap("Trener  /  "+data.trainer(),normal,10,518)) { text(38,y,10,MUTED,false,s); y+=14; }
        y+=12;
        if(data.empty()) {
            box(38,y,519,92,PALE);
            text(54,y+34,14,INK,true,"Nema podataka za odabrani period.");
            text(54,y+58,10,MUTED,false,"Nema zakazanih treninga ni evidentiranih mjerenja.");
            return;
        }
        long done=data.count(WorkoutStatus.COMPLETED);
        long planned=data.workouts().size()-data.count(WorkoutStatus.CANCELLED);
        String[] names={"PLANIRANO","ZAVRŠENO","PREKINUTO","REALIZACIJA"};
        String[] values={""+planned,""+done,""+data.count(WorkoutStatus.STOPPED),
                planned==0?"—":Math.round(100.0*done/planned)+" %"};
        for(int i=0;i<4;i++){
            int x=38+132*i;
            box(x,y,123,68,i==3?INK:PALE);
            text(x+12,y+20,8,i==3?WHITE:MUTED,true,names[i]);
            text(x+12,y+53,23,i==3?LIME:INK,true,values[i]);
        }
        y+=86;
        text(38,y,9,MUTED,false,"Realizacija je udio završenih treninga u planu. Otkazani treninzi se izostavljaju.");
        y+=37;
        text(38,y,15,INK,true,"Tjelesna mjerenja");
        y+=12;
        if(data.measurements().history().isEmpty()) {
            text(38,y+18,11,MUTED,false,"U ovom periodu nema evidentiranih mjerenja.");
            return;
        }
        box(38,y,519,24,INK);
        text(50,y+16,9,WHITE,true,"MJERA");
        right(275,y+16,9,WHITE,true,"POČETAK");
        right(410,y+16,9,WHITE,true,"POSLJEDNJE");
        right(545,y+16,9,WHITE,true,"PROMJENA");
        y+=24;
        for(var metric:data.measurements().metrics()){
            var points=metric.points();
            if(points.isEmpty()) continue;
            var first=points.getLast();
            var last=points.getFirst();
            box(38,y+37,519,0.7f,LINE);
            text(50,y+22,10,INK,true,metric.label());
            String unit=" "+metric.unit();
            if(points.size()>1) {
                right(275,y+16,10,INK,false,num(first.value())+unit);
                right(275,y+29,8,MUTED,false,DATE.format(first.date()));
            } else right(275,y+22,10,MUTED,false,"—");
            right(410,y+16,10,INK,true,num(last.value())+unit);
            right(410,y+29,8,MUTED,false,DATE.format(last.date()));
            var delta=last.value().subtract(first.value());
            right(545,y+22,10,GREEN,true,points.size()==1?"—":(delta.signum()>0?"+":"")+num(delta)+unit);
            y+=38;
        }
        text(38,y+16,8.5f,MUTED,false,"Za promjenu su potrebna dva datuma. Za svaki dan koristi se posljednji unos pojedine mjere.");
        y+=50;
        var series=data.measurements().metrics().stream().filter(m->m.points().size()>1).findFirst();
        if(series.isPresent() && y+139<787) chart(series.get());
    }

    private void chart(Measurements.Series metric) throws IOException {
        var points=metric.points().reversed();
        text(38,y,14,INK,true,metric.label()+" kroz period");
        right(557,y,10,GREEN,true,metric.unit());
        double low=points.stream().mapToDouble(p->p.value().doubleValue()).min().orElseThrow();
        double high=points.stream().mapToDouble(p->p.value().doubleValue()).max().orElseThrow();
        var start=points.getFirst().date();
        var end=points.getLast().date();
        long days=ChronoUnit.DAYS.between(start,end);
        for(int i=0;i<3;i++) box(40,y+23+i*40,460,0.6f,LINE);
        if(high!=low) right(556,y+26,9,MUTED,false,num(BigDecimal.valueOf(high)));
        right(556,y+(high==low?66:106),9,MUTED,false,num(BigDecimal.valueOf(low)));
        pen.setStrokingColor(0.09f,0.40f,0.29f);
        pen.setLineWidth(2);
        float lastX=0,lastY=0;
        for(var point:points){
            float x=40+460f*ChronoUnit.DAYS.between(start,point.date())/days;
            float top=y+23+(high==low?40:(float)(80*(high-point.value().doubleValue())/(high-low)));
            if(lastX>0){pen.moveTo(lastX,H-lastY);pen.lineTo(x,H-top);pen.stroke();}
            box(x-2.5f,top-2.5f,5,5,GREEN);
            lastX=x;lastY=top;
        }
        text(38,y+124,9,MUTED,false,DATE.format(start));
        right(500,y+124,9,MUTED,false,DATE.format(end));
    }

    private void section(boolean workouts) throws IOException {
        text(38,y,15,INK,true,workouts?"Treninzi po zakazanom terminu":"Historija mjerenja");
        y+=12;
        box(38,y,519,24,INK);
        text(48,y+16,8,WHITE,true,workouts?"TERMIN  /  SARAJEVO":"DATUM");
        if(workouts) {
            text(180,y+16,8,WHITE,true,"TRENING");
            right(546,y+16,8,WHITE,true,"STATUS");
        } else {
            text(120,y+16,8,WHITE,true,"IZVOR");
            text(202,y+16,8,WHITE,true,"VRIJEDNOSTI");
        }
        y+=24;
    }

    private void details() throws IOException {
        page();
        if(!data.workouts().isEmpty()){
            section(true);
            for(var w:data.workouts()) {
                var lines=wrap(w.name(),normal,10,254);
                float h=15+lines.size()*14;
                if(y+h>770){page();section(true);}
                text(48,y+18,9,MUTED,false,TIME.format(w.scheduledAt().atZone(ProgressReport.ZONE)));
                for(int i=0;i<lines.size();i++)text(180,y+18+i*14,10,INK,false,lines.get(i));
                String status=switch(w.status()){
                    case COMPLETED -> "Završen";
                    case STOPPED -> "Prekinut";
                    case CANCELLED -> "Otkazan";
                    case MISSED -> "Propušten";
                    case ASSIGNED -> "Dodijeljen";
                    case IN_PROGRESS -> "U toku";
                    case SKIPPED -> "Preskočen";
                };
                right(546,y+18,9,GREEN,true,status);
                y+=h;
                box(38,y,519,0.6f,LINE);
            }
            y+=38;
        }
        if(data.measurements().history().isEmpty()) return;
        if(y+95>770)page();
        section(false);
        for(var row:data.measurements().history().reversed()){
            List<String> values=new ArrayList<>();
            for(var m:Measurements.Metric.values()){
                var v=m.read.apply(row.data());
                if(v!=null) values.add(m.label+" "+num(v)+" "+m.unit());
            }
            var lines=new ArrayList<String>();
            String line="";
            for (String field:values) {
                String next=line.isEmpty()?field:line+"   /   "+field;
                if (width(normal,9,next)>340) {
                    lines.add(line);
                    line=field;
                } else line=next;
            }
            lines.add(line);
            float h=16+lines.size()*13;
            if(y+h>770){page();section(false);}
            text(48,y+18,9,MUTED,false,DATE.format(row.data().date()));
            String source=switch(row.source()){
                case "TRAINER" -> "Trener";
                case "CLIENT" -> "Klijent";
                default -> "Upitnik";
            };
            text(120,y+18,9,GREEN,true,source);
            for(int i=0;i<lines.size();i++) text(202,y+18+i*13,9,INK,false,lines.get(i));
            y+=h;
            box(38,y,519,0.6f,LINE);
        }
    }
}
