package ba.fitnesspromjena.desktop.controller;

import ba.fitnesspromjena.core.model.Measurements;
import ba.fitnesspromjena.core.model.ProgressReport;
import ba.fitnesspromjena.core.model.WorkoutOverview;
import ba.fitnesspromjena.core.model.WorkoutStatus;
import java.math.BigDecimal;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ProgressPdfTest {
    static ProgressReport sample(int count, boolean measures) {
        var day=LocalDate.of(2026,12,1);
        var sessions=new ArrayList<WorkoutOverview>();
        String[] names={"Noge i gluteus","Prsa i triceps","Leđa i biceps","Ramena i ruke"};
        for(int i=0;i<count;i++){
            String name=count>20 ? "Čučanj i vježbe snage ".repeat(6)+i : names[i%4];
            sessions.add(new WorkoutOverview(i+1,1,"Ena Đurić",name,
                    day.plusDays(i*2%31).atTime(17,30).atZone(ProgressReport.ZONE).toInstant(),
                    i==4?WorkoutStatus.STOPPED:i==9?WorkoutStatus.CANCELLED:
                    i==11?WorkoutStatus.ASSIGNED:WorkoutStatus.COMPLETED));
        }
        var history=new ArrayList<Measurements.Entry>();
        if(measures) for(int n=4;n>=0;n--){
            history.add(new Measurements.Entry(new Measurements.Input(day.plusDays(n*7),
                    new BigDecimal(List.of("84.50","83.75","84.10","83.20","82.25").get(n)),
                    BigDecimal.valueOf(101+n*0.5),BigDecimal.valueOf(89-n),BigDecimal.valueOf(95-n*0.5),
                    BigDecimal.valueOf(34+n*0.5),BigDecimal.valueOf(57+n*0.5)),
                    n==0?"QUESTIONNAIRE":n%2==0?"TRAINER":"CLIENT"));
        }
        return new ProgressReport("Ena Đurić","Željko Čolić",day,day.plusDays(30),sessions,
                Measurements.report(day.plusDays(30),history));
    }

    @Test void printedValuesUseEntirePeriodAndExcludeCancellations() throws Exception {
        try(var doc=Loader.loadPDF(ProgressPdf.render(sample(12,true)))){
            assertEquals(2,doc.getNumberOfPages());
            String text=new PDFTextStripper().getText(doc);
            for(String word:List.of("Ena Đurić","Željko Čolić","-2,25 kg","82 %","Upitnik","Prekinut","Otkazan","Leđa"))
                assertTrue(text.contains(word),word);
        }
    }

    @Test void emptyAndLongPeriodsOpen() throws Exception {
        try(var doc=Loader.loadPDF(ProgressPdf.render(sample(0,false)))){
            assertEquals(1,doc.getNumberOfPages());
            assertTrue(new PDFTextStripper().getText(doc).contains("Nema podataka"));
        }
        try(var doc=Loader.loadPDF(ProgressPdf.render(sample(80,false)))){
            assertTrue(doc.getNumberOfPages()>3);
            assertTrue(new PDFTextStripper().getText(doc).contains("79"));
        }
    }

    @Test void singleDateAndMissingMeasuresDoNotProduceInventedChange() throws Exception {
        var d=LocalDate.of(2026,12,1);
        var one=new Measurements.Entry(new Measurements.Input(d,null,null,new BigDecimal("84.5"),null,null,null),"CLIENT");
        var report=new ProgressReport("Test","Trener",d,d,List.of(),Measurements.report(d,List.of(one)));
        try(var doc=Loader.loadPDF(ProgressPdf.render(report))){
            String text=new PDFTextStripper().getText(doc);
            assertTrue(text.contains("84,5 cm"));
            assertFalse(text.contains("0 kg"));
            assertFalse(text.contains("0 %"));
        }
    }

    @Test void existingFileIsPreserved(@TempDir Path folder) throws Exception {
        Path file=folder.resolve("test.pdf");
        ReportPane.write(file,sample(12,true));
        byte[] before=Files.readAllBytes(file);
        assertThrows(FileAlreadyExistsException.class,()->ReportPane.write(file,sample(0,false)));
        assertArrayEquals(before,Files.readAllBytes(file));
    }
}
