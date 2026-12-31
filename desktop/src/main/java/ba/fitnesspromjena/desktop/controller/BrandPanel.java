package ba.fitnesspromjena.desktop.controller;

import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

public final class BrandPanel extends StackPane {
    private final Canvas lines = new Canvas();
    private final javafx.scene.image.ImageView logo = TrainerTheme.mark(340);

    public BrandPanel() {
        getStyleClass().add("brand");
        var top = new Label("SNAGA JE U");
        var bottom = new Label("PROMJENI.");
        top.getStyleClass().add("slogan");
        bottom.getStyleClass().addAll("slogan", "lime");
        var text = new VBox(-10, top, bottom);
        text.setAlignment(Pos.CENTER);
        var center = new VBox(16, logo, text);
        center.setAlignment(Pos.CENTER);
        lines.setManaged(false);
        getChildren().addAll(lines, center);
        setMinWidth(260);
        setMaxWidth(Double.MAX_VALUE);
    }

    @Override protected void layoutChildren() {
        double w = getWidth(), h = getHeight();
        logo.setFitWidth(Math.min(380, Math.min(w * .66, h * .49)));
        lines.setWidth(w);
        lines.setHeight(h);
        var g = lines.getGraphicsContext2D();
        g.clearRect(0, 0, w, h);
        g.setLineWidth(1.2);
        for (int i = 0; i < 24; i++) {
            g.setStroke(Color.web("#b9ff39", .22 - .009 * i));
            g.strokeLine(0, h * .49 - i * 13, w * .44 - i * 11, 0);
            g.strokeLine(w, h * .5 + i * 13, w * .56 + i * 11, h);
        }
        g.setFill(Color.web("#b9ff39"));
        for (int i = 0; i < 3; i++) {
            double x = w / 2 - 27 + 16 * i;
            g.fillPolygon(new double[]{x,x+10,x+22,x+12}, new double[]{h-40,h-40,h-62,h-62},4);
        }
        super.layoutChildren();
    }
}
