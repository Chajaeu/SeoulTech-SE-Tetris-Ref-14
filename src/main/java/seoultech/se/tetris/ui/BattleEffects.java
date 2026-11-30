package seoultech.se.tetris.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.ParallelTransition;
import javafx.animation.RotateTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.TranslateTransition;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

/**
 * Short, mouse-transparent battle animations. The layer is a sibling of the
 * board, rather than a child: PlayUI.drawCells() clears the board's children
 * each frame. No animation touches Core, networking, or input handling.
 */
final class BattleEffects implements AutoCloseable {
    private static final Duration LABEL_DURATION = Duration.millis(950);
    private final Pane parent;
    private final Pane board;
    private final Pane layer = new Pane();
    private final List<Animation> running = new ArrayList<>();
    private boolean closed;

    BattleEffects(Pane parent, Pane board) {
        this.parent = parent;
        this.board = board;
        layer.setManaged(false);
        layer.setPickOnBounds(false);
        layer.setMouseTransparent(true);
        layer.layoutXProperty().bind(board.layoutXProperty());
        layer.layoutYProperty().bind(board.layoutYProperty());
        layer.prefWidthProperty().bind(board.widthProperty());
        layer.prefHeightProperty().bind(board.heightProperty());
        parent.getChildren().add(layer);
    }

    void showClear(int clearedLines, int combo) {
        if (clearedLines < 1) return;
        AudioManager.playClear();
        if (combo >= 2) {
            popup("COMBO x" + combo + "!", "#FFB3FA", 0.28, 34);
            particles(Color.web("#FF63DC"), 9);
        } else {
            String text = clearedLines == 1 ? "LINE CLEAR!" : clearedLines + " LINES CLEAR!";
            popup(text, "#EAFBFF", 0.28, 24);
        }
    }

    /** For local play, the number of transmitted rows is known. */
    void showAttackSent(int rows) {
        AudioManager.playAttack();
        popup(rows > 0 ? "ATTACK +" + rows : "ATTACK!", "#FFE15C", 0.48, 32);
        particles(Color.web("#FFC247"), 12);
        flash(Color.web("#FFD84D"));
    }

    void showIncoming(int rows) {
        if (rows < 1) return;
        AudioManager.playIncoming();
        popup("INCOMING +" + rows, "#FF7979", 0.56, 29);
        flash(Color.web("#FF6262"));
    }

    private double width() {
        return board.getWidth() > 0 ? board.getWidth() : board.getPrefWidth();
    }

    private double height() {
        return board.getHeight() > 0 ? board.getHeight() : board.getPrefHeight();
    }

    private void popup(String text, String color, double verticalPosition, int fontSize) {
        if (closed) return;
        Label label = new Label(text);
        label.setId("battle-effect-label");
        label.setStyle("-fx-text-fill: " + color + ";"
                + "-fx-font-family: 'Arial Black'; -fx-font-weight: bold;"
                + "-fx-font-size: " + fontSize + "px;"
                + "-fx-effect: dropshadow(gaussian, #0B1020, 5, 0.9, 2, 3);");
        label.setMouseTransparent(true);
        layer.getChildren().add(label);
        label.applyCss();
        label.autosize();
        label.relocate((width() - label.prefWidth(-1)) / 2,
                height() * verticalPosition - label.prefHeight(-1) / 2);

        FadeTransition fade = new FadeTransition(LABEL_DURATION, label);
        fade.setFromValue(1);
        fade.setToValue(0);
        TranslateTransition rise = new TranslateTransition(LABEL_DURATION, label);
        rise.setFromY(12);
        rise.setToY(-32);
        ScaleTransition scale = new ScaleTransition(LABEL_DURATION, label);
        scale.setFromX(0.78);
        scale.setFromY(0.78);
        scale.setToX(1.10);
        scale.setToY(1.10);
        playAndRemove(label, new ParallelTransition(fade, rise, scale));
    }

    private void particles(Color color, int count) {
        if (closed) return;
        for (int i = 0; i < count; i++) {
            // Reproducible spread; the particles last less than a second.
            double angle = 2 * Math.PI * i / count;
            Rectangle spark = new Rectangle(6, 6, color);
            spark.setArcWidth(2);
            spark.setArcHeight(2);
            spark.relocate(width() / 2, height() * 0.48);
            layer.getChildren().add(spark);
            TranslateTransition move = new TranslateTransition(Duration.millis(680), spark);
            move.setToX(Math.cos(angle) * (45 + i % 3 * 15));
            move.setToY(Math.sin(angle) * (48 + i % 4 * 12));
            FadeTransition fade = new FadeTransition(Duration.millis(680), spark);
            fade.setFromValue(0.95);
            fade.setToValue(0);
            RotateTransition rotate = new RotateTransition(Duration.millis(680), spark);
            rotate.setByAngle(200);
            playAndRemove(spark, new ParallelTransition(move, fade, rotate));
        }
    }

    private void flash(Color color) {
        if (closed) return;
        Rectangle outline = new Rectangle(Math.max(0, width() - 6), Math.max(0, height() - 6));
        outline.relocate(3, 3);
        outline.setArcWidth(12);
        outline.setArcHeight(12);
        outline.setFill(Color.TRANSPARENT);
        outline.setStroke(color);
        outline.setStrokeWidth(6);
        outline.setMouseTransparent(true);
        layer.getChildren().add(outline);
        FadeTransition fade = new FadeTransition(Duration.millis(470), outline);
        fade.setFromValue(0.95);
        fade.setToValue(0);
        playAndRemove(outline, fade);
    }

    private void playAndRemove(Node node, Animation animation) {
        running.add(animation);
        animation.setOnFinished(e -> {
            layer.getChildren().remove(node);
            running.remove(animation);
        });
        animation.play();
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        for (Animation animation : List.copyOf(running)) animation.stop();
        running.clear();
        layer.getChildren().clear();
        layer.layoutXProperty().unbind();
        layer.layoutYProperty().unbind();
        layer.prefWidthProperty().unbind();
        layer.prefHeightProperty().unbind();
        parent.getChildren().remove(layer);
    }
}
