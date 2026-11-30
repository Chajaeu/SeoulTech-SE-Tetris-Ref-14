package seoultech.se.tetris.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;

/** A small mute button added above existing FXML, without editing any FXML. */
final class AudioUi {
    private AudioUi() {}

    static void install(Pane container) {
        Button toggle = new Button();
        toggle.setId("audioToggleButton");
        toggle.setFocusTraversable(false);
        toggle.setPrefSize(134, 32);
        toggle.setMinSize(134, 32);
        toggle.setStyle("-fx-background-color: rgba(12, 26, 49, 0.87);"
                + "-fx-text-fill: #FFFFFF; -fx-font-size: 12px;"
                + "-fx-font-weight: bold; -fx-background-radius: 8px;"
                + "-fx-border-color: #9CAEC9; -fx-border-radius: 8px;");
        refreshLabel(toggle);
        toggle.setOnAction(e -> {
            AudioManager.toggleMute();
            refreshLabel(toggle);
        });
        if (container instanceof StackPane) {
            StackPane.setAlignment(toggle, Pos.TOP_RIGHT);
            StackPane.setMargin(toggle, new Insets(12, 14, 0, 0));
        } else {
            toggle.setLayoutX(Math.max(0, container.getPrefWidth() - 148));
            toggle.setLayoutY(12);
        }
        container.getChildren().add(toggle);
    }

    private static void refreshLabel(Button button) {
        button.setText(AudioManager.isMuted() ? "SOUND OFF" : "SOUND ON");
    }
}
