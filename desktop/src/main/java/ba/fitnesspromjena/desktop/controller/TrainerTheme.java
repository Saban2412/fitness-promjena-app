package ba.fitnesspromjena.desktop.controller;

import javafx.scene.control.Dialog;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.shape.SVGPath;
import javafx.scene.text.Font;

public final class TrainerTheme {
    private TrainerTheme() {}

    private static String resource(String name) {
        return TrainerTheme.class.getResource("/brand/" + name).toExternalForm();
    }

    public static void fonts() {
        for (String file : new String[]{"Inter_400Regular", "Inter_700Bold", "BarlowCondensed_700Bold"})
            Font.loadFont(resource(file + ".ttf"), 14);
    }

    public static Image logo(int size) {
        return new Image(resource("fitness-promjena-white.png"), size, size, true, true);
    }

    static ImageView mark(double size) {
        var view = new ImageView(logo(720));
        view.setFitWidth(size);
        view.setPreserveRatio(true);
        view.setAccessibleText("Fitness Promjena");
        return view;
    }

    static void date(javafx.scene.control.DatePicker picker) {
        var format = java.time.format.DateTimeFormatter.ofPattern("dd.MM.uuuu.");
        picker.setConverter(new javafx.util.converter.LocalDateStringConverter(format, format));
    }

    static void style(Dialog<?> dialog) {
        dialog.getDialogPane().getStylesheets().add(
                TrainerTheme.class.getResource("/css/trainer.css").toExternalForm());
    }

    enum Glyph {
        EYE("M1 12Q12-4 23 12Q12 28 1 12Z M15 12a3 3 0 1 1-6 0a3 3 0 1 1 6 0"),
        HIDE("M2 2l20 20 M5 7L1 12q6 9 14 7 M10 5q7-2 13 7l-3 4"),
        HOME("M2 2h8v8H2z M14 2h8v8h-8z M2 14h8v8H2z M14 14h8v8h-8z"),
        PEOPLE("M14 8a4 4 0 1 1-8 0a4 4 0 1 1 8 0 M2 21v-2q0-4 5-4h6q5 0 5 4v2 M17 4q6 4 0 8 M20 15q3 1 3 5"),
        CALENDAR("M3 5h18v16H3z M7 2v6 M17 2v6 M3 11h18 M8 16h2 M14 16h2"),
        WEIGHT("M2 12h2 M4 8v8 M7 5v14 M7 12h10 M17 5v14 M20 8v8 M20 12h2"),
        FILE("M5 2h10l5 5v15H5z M14 2v6h6 M9 12h7 M9 16h5"),
        PLUS("M3 3h18v18H3z M7 12h10 M12 7v10"),
        EXIT("M10 3H3v18h7 M9 12h13 M17 7l5 5-5 5"),
        BELL("M3 18h18l-2-4V9a7 7 0 0 0-14 0v5z M10 21q2 2 4 0 M12 1v1"),
        CHECK("M22 12a10 10 0 1 1-10-10q3 0 5 1 M8 11l4 4L22 5"),
        REFRESH("M21 4v6h-6 M3 20v-6h6 M4 8a9 9 0 0 1 17 2 M20 16a9 9 0 0 1-17-2"),
        ARROW("M4 12h16 M14 6l6 6-6 6");
        final String path;
        Glyph(String path) { this.path = path; }
    }

    static SVGPath icon(Glyph glyph) {
        var path = new SVGPath();
        path.setContent(glyph.path);
        path.getStyleClass().add("glyph");
        path.setScaleX(.84);
        path.setScaleY(.84);
        return path;
    }
}
