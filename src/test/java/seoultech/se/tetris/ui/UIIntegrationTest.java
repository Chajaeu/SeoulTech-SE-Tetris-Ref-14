package seoultech.se.tetris.ui;

import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.LinearGradient;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import seoultech.se.tetris.game.Cell;
import seoultech.se.tetris.game.Board;
import seoultech.se.tetris.game.Game;
import seoultech.se.tetris.infra.dto.Difficulty;
import seoultech.se.tetris.infra.dto.DisplaySize;
import seoultech.se.tetris.infra.dto.GameMode;
import seoultech.se.tetris.infra.dto.ScoreDTO;
import seoultech.se.tetris.infra.dto.SettingsDTO;
import seoultech.se.tetris.infra.integration.GameSessionService;
import seoultech.se.tetris.infra.integration.P2PGameBridge;
import seoultech.se.tetris.infra.integration.P2PUiCoordinator;
import seoultech.se.tetris.infra.network.VersusMode;
import seoultech.se.tetris.infra.persistence.ScoreRepository;
import seoultech.se.tetris.infra.persistence.SettingsRepository;

import java.lang.reflect.Field;
import java.net.ServerSocket;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * JavaFX 화면과 저장소·Core 연동을 함께 확인하는 테스트.
 * 화면/버튼 접근은 반드시 FX Application Thread에서 진행한다.
 * 저장소는 @TempDir의 별도 홈을 사용하므로 사용자의 실제 점수·설정을 건드리지 않는다.
 * 이 테스트는 화면을 사용할 수 있는 macOS/Windows 데스크톱에서 실행한다.
 */
class UIIntegrationTest {
    @TempDir
    static Path tempHome;

    private static String previousHome;
    private Stage stage;

    @BeforeAll
    static void startJavaFx() throws Exception {
        previousHome = System.getProperty("user.home");

        // JavaFX 네이티브 캐시를 로드한 뒤 저장소만 임시 홈을 사용한다.
        CountDownLatch started = new CountDownLatch(1);
        try {
            Platform.startup(started::countDown);
        } catch (IllegalStateException alreadyRunning) {
            // 다른 테스트에서 JavaFX Toolkit을 이미 시작한 경우
            Platform.runLater(started::countDown);
        }
        assertTrue(started.await(20, TimeUnit.SECONDS), "JavaFX Toolkit 시작 실패");
        Platform.setImplicitExit(false);
        onFx(() -> new javafx.scene.text.Text("UI").getLayoutBounds());
        System.setProperty("user.home", tempHome.toString());
    }

    @AfterAll
    static void restoreUserHome() {
        if (previousHome != null) {
            System.setProperty("user.home", previousHome);
        }
        // JavaFX 런타임이 Gradle 테스트 프로세스를 붙잡지 않도록 마지막에 종료한다.
        Platform.exit();
    }

    @BeforeEach
    void cleanTestData() {
        assertTrue(new SettingsRepository().resetSettings());
        assertTrue(new ScoreRepository().resetScoreboard());
    }

    @AfterEach
    void closeWindow() throws Exception {
        onFx(() -> {
            if (stage != null) {
                stage.close();
                stage = null;
            }
            return null;
        });
    }

    private static <T> T onFx(Callable<T> action) throws Exception {
        if (Platform.isFxApplicationThread()) {
            return action.call();
        }
        FutureTask<T> task = new FutureTask<>(action);
        Platform.runLater(task);
        try {
            return task.get(20, TimeUnit.SECONDS);
        } catch (ExecutionException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof Exception e)
                throw e;
            if (cause instanceof Error error)
                throw error;
            throw new RuntimeException(cause);
        }
    }

    private static <T extends javafx.scene.Node> T node(Parent root, String id, Class<T> type) {
        javafx.scene.Node found = root.lookup("#" + id);
        assertNotNull(found, "UI 요소를 찾을 수 없습니다: " + id);
        return type.cast(found);
    }

    private static KeyEvent pressed(KeyCode code) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false);
    }

    @Test
    void resolutionSizeAndEnumConversionMatchSettings() {
        assertEquals(960, UIResolution.Size.SMALL.getWidth());
        assertEquals(540, UIResolution.Size.SMALL.getHeight());
        assertEquals(1024, UIResolution.Size.MEDIUM.getWidth());
        assertEquals(576, UIResolution.Size.MEDIUM.getHeight());
        assertEquals(1280, UIResolution.Size.LARGE.getWidth());
        assertEquals(720, UIResolution.Size.LARGE.getHeight());
        for (UIResolution.Size size : UIResolution.Size.values()) {
            assertSame(size, UIResolution.Size.fromDisplaySize(size.toDisplaySize()));
        }
        assertSame(UIResolution.Size.MEDIUM, UIResolution.loadSavedSize());
        SettingsDTO settings = new SettingsRepository().loadSettings();
        settings.setDisplaySize(DisplaySize.LARGE);
        assertTrue(new SettingsRepository().saveSettings(settings));
        assertSame(UIResolution.Size.LARGE, UIResolution.loadSavedSize());
    }

    @Test
    void scoreFormattingAndKeyCopyPreserveExpectedFields() {
        assertEquals("0", Scoreboard.formatScore(0));
        assertEquals("1,234,567", Scoreboard.formatScore(1_234_567));
        SettingsDTO source = SettingsDTO.defaults();
        source.setKeyLeft("A");
        source.setKeyRight("D");
        source.setKeyDown("S");
        source.setKeyRotate("W");
        source.setKeyDrop("SPACE");
        source.setKeyPause("P");
        SettingsDTO destination = SettingsDTO.defaults();
        destination.setDifficulty(Difficulty.HARD);
        KeySetting.copyKeys(source, destination);
        assertEquals("A", destination.getKeyLeft());
        assertEquals("D", destination.getKeyRight());
        assertEquals("S", destination.getKeyDown());
        assertEquals("W", destination.getKeyRotate());
        assertEquals("SPACE", destination.getKeyDrop());
        assertEquals("P", destination.getKeyPause());
        assertEquals(Difficulty.HARD, destination.getDifficulty());
        assertTrue(destination.isValid());
    }

    @Test
    void rendererDistinguishesEmptyStandardAndItemCells() throws Exception {
        onFx(() -> {
            Cell empty = new Cell();
            Cell normal = new Cell('I');
            Cell item = new Cell('L', true, 'I');
            StackPane emptyNode = BlockRenderer.createCell(empty, 24, false);
            StackPane normalNode = BlockRenderer.createCell(normal, 24, false);
            StackPane itemNode = BlockRenderer.createCell(item, 24, true);
            assertSame(empty, emptyNode.getUserData());
            assertEquals(1, emptyNode.getChildren().size());
            assertEquals(1, normalNode.getChildren().size());
            assertEquals(2, itemNode.getChildren().size());
            assertEquals("L", ((Label) itemNode.getChildren().get(1)).getText());
            assertEquals(Color.web("#081423"), BlockRenderer.colorFor(empty, false));
            assertEquals(Color.web("#FFD329"), BlockRenderer.colorFor(item, false));
            assertEquals(Color.web("#F7F7F2"), BlockRenderer.colorFor(item, true));
            assertEquals(Color.WHITE, ((Rectangle) normalNode.getChildren().get(0)).getStroke());
            for (char type : "IJLOSTZ".toCharArray()) {
                Cell block = new Cell(type);
                assertNotEquals(BlockRenderer.colorFor(block, false), BlockRenderer.colorFor(block, true));
            }
            return null;
        });
    }

    @Test
    void recordHighlightStylesCanBeAppliedAndCleared() throws Exception {
        onFx(() -> {
            for (int column = 0; column < 3; column++) {
                Label cell = new Label("Rank");
                UIInteraction.markRecord(cell, true, column);
                assertTrue(cell.getStyleClass().contains("record-cell"));
                assertTrue(cell.getPseudoClassStates().contains(PseudoClass.getPseudoClass("new-record")));
                if (column == 0)
                    assertTrue(cell.getStyleClass().contains("record-start"));
                if (column == 2)
                    assertTrue(cell.getStyleClass().contains("record-end"));
                UIInteraction.markRecord(cell, false, column);
                assertFalse(cell.getPseudoClassStates().contains(PseudoClass.getPseudoClass("new-record")));
            }
            return null;
        });
    }

    @Test
    void scoreboardFiltersByModeAndDifficultyAndMarksNewRecord() throws Exception {
        ScoreRepository repository = new ScoreRepository();
        ScoreDTO normalEasy = new ScoreDTO("EASY_PLAYER", 12345, GameMode.NORMAL, Difficulty.EASY);
        assertTrue(repository.saveScore(normalEasy));
        assertTrue(repository.saveScore("ITEM_PLAYER", 900, GameMode.ITEM, Difficulty.EASY));
        assertTrue(repository.saveScore("HARD_PLAYER", 500, GameMode.NORMAL, Difficulty.HARD));
        AtomicInteger closed = new AtomicInteger();
        onFx(() -> {
            Parent root = Scoreboard.create(GameMode.NORMAL, Difficulty.EASY, normalEasy.getId(),
                    closed::incrementAndGet);
            assertTrue(node(root, "easyDifficultyButton", ToggleButton.class).isSelected());
            assertTrue(node(root, "normalModeButton", ToggleButton.class).isSelected());
            Label topName = node(root, "name1", Label.class);
            assertEquals("EASY_PLAYER", topName.getText());
            assertEquals("12,345", node(root, "score1", Label.class).getText());
            assertTrue(topName.getPseudoClassStates().contains(PseudoClass.getPseudoClass("new-record")));
            node(root, "itemModeButton", ToggleButton.class).fire();
            assertEquals("ITEM_PLAYER", topName.getText());
            assertFalse(topName.getPseudoClassStates().contains(PseudoClass.getPseudoClass("new-record")));
            node(root, "normalModeButton", ToggleButton.class).fire();
            node(root, "hardDifficultyButton", ToggleButton.class).fire();
            assertEquals("HARD_PLAYER", topName.getText());
            assertEquals("—", node(root, "name2", Label.class).getText());
            node(root, "closeButton", Button.class).fire();
            assertEquals(1, closed.get());
            return null;
        });
    }

    @Test
    void keySettingSavesChangedKeyAndResetRestoresDefaults() throws Exception {
        AtomicReference<SettingsDTO> submitted = new AtomicReference<>();
        onFx(() -> {
            Parent root = KeySetting.create(SettingsDTO.defaults(), keys -> {
                submitted.set(keys);
                return true;
            });
            node(root, "leftKeyButton", Button.class).fire();
            assertEquals("PRESS KEY", node(root, "leftKeyButton", Button.class).getText());
            Event.fireEvent(root, pressed(KeyCode.A));
            node(root, "saveButton", Button.class).fire();
            assertNotNull(submitted.get());
            assertEquals("A", submitted.get().getKeyLeft());
            assertEquals("RIGHT", submitted.get().getKeyRight());
            assertTrue(node(root, "keySettingStatus", Label.class).getText().contains("저장"));
            node(root, "resetButton", Button.class).fire();
            assertEquals("LEFT", node(root, "leftKeyButton", Button.class).getText());
            node(root, "saveButton", Button.class).fire();
            assertEquals("LEFT", submitted.get().getKeyLeft());
            return null;
        });
    }

    @Test
    void keySettingRejectsDuplicateKeysAndDoesNotSaveWhenCancelled() throws Exception {
        AtomicInteger saves = new AtomicInteger();
        onFx(() -> {
            Parent root = KeySetting.create(SettingsDTO.defaults(), keys -> {
                saves.incrementAndGet();
                return true;
            });
            node(root, "leftKeyButton", Button.class).fire();
            Event.fireEvent(root, pressed(KeyCode.RIGHT));
            node(root, "saveButton", Button.class).fire();
            assertEquals(0, saves.get());
            assertTrue(node(root, "keySettingStatus", Label.class).getText().contains("중복"));
            node(root, "closeButton", Button.class).fire();
            assertEquals(0, saves.get());
            return null;
        });
    }

    @Test
    void settingsSaveChangesResolutionAndColorblindMode() throws Exception {
        AtomicReference<UIResolution.Size> saved = new AtomicReference<>();
        onFx(() -> {
            Parent root = Setting.create(UIResolution.Size.SMALL, saved::set);
            assertTrue(node(root, "smallResolutionButton", ToggleButton.class).isSelected());
            node(root, "largeResolutionButton", ToggleButton.class).fire();
            node(root, "colorblindOnButton", ToggleButton.class).fire();
            node(root, "saveButton", Button.class).fire();
            assertEquals(UIResolution.Size.LARGE, saved.get());
            return null;
        });
        SettingsDTO stored = new SettingsRepository().loadSettings();
        assertEquals(DisplaySize.LARGE, stored.getDisplaySize());
        assertTrue(stored.isColorblindMode());
    }

    @Test
    void settingsResetAndScoreboardResetAreDeferredUntilSave() throws Exception {
        ScoreRepository scores = new ScoreRepository();
        assertTrue(scores.saveScore("BEFORE_RESET", 1000, GameMode.NORMAL, Difficulty.NORMAL));
        SettingsDTO settings = SettingsDTO.defaults();
        settings.setDisplaySize(DisplaySize.LARGE);
        settings.setColorblindMode(true);
        assertTrue(new SettingsRepository().saveSettings(settings));
        AtomicInteger resetCallbacks = new AtomicInteger();
        onFx(() -> {
            Parent root = Setting.create(UIResolution.Size.LARGE, size -> {
            }, resetCallbacks::incrementAndGet);
            node(root, "scoreboardResetButton", Button.class).fire();
            node(root, "resetButton", Button.class).fire();
            assertTrue(node(root, "mediumResolutionButton", ToggleButton.class).isSelected());
            assertFalse(node(root, "colorblindOnButton", ToggleButton.class).isSelected());
            assertEquals(1, scores.getTopScores(GameMode.NORMAL, Difficulty.NORMAL).size());
            assertEquals(DisplaySize.LARGE, new SettingsRepository().loadSettings().getDisplaySize());
            node(root, "saveButton", Button.class).fire();
            assertEquals(1, resetCallbacks.get());
            return null;
        });
        assertTrue(scores.getTopScores(GameMode.NORMAL, Difficulty.NORMAL).isEmpty());
        assertEquals(DisplaySize.MEDIUM, new SettingsRepository().loadSettings().getDisplaySize());
        assertFalse(new SettingsRepository().loadSettings().isColorblindMode());
    }

    @Test
    void settingsOpensKeyPopupAndDoesNotOpenDuplicate() throws Exception {
        onFx(() -> {
            Parent root = Setting.create(UIResolution.Size.MEDIUM);
            Button keys = node(root, "keySettingButton", Button.class);
            keys.fire();
            Parent popup = node(root, "keySettingPopup", Parent.class);
            keys.fire();
            assertSame(popup, node(root, "keySettingPopup", Parent.class));
            node(popup, "closeButton", Button.class).fire();
            assertNull(root.lookup("#keySettingPopup"));
            return null;
        });
    }

    @Test
    void pauseAndGameOverButtonsInvokeCallbacks() throws Exception {
        AtomicInteger resumed = new AtomicInteger();
        AtomicInteger wentMain = new AtomicInteger();
        AtomicInteger retried = new AtomicInteger();
        onFx(() -> {
            Pane container = new Pane();
            Parent pause = Pause.create(resumed::incrementAndGet, wentMain::incrementAndGet);
            container.getChildren().add(pause);
            node(pause, "resumeButton", Button.class).fire();
            assertEquals(1, resumed.get());
            assertFalse(container.getChildren().contains(pause));

            Parent otherPause = Pause.create(resumed::incrementAndGet, wentMain::incrementAndGet);
            node(otherPause, "mainMenuButton", Button.class).fire();
            assertEquals(1, wentMain.get());

            Parent gameOver = GameOver.create(retried::incrementAndGet, wentMain::incrementAndGet);
            node(gameOver, "retryButton", Button.class).fire();
            node(gameOver, "mainMenuButton", Button.class).fire();
            assertEquals(1, retried.get());
            assertEquals(2, wentMain.get());
            return null;
        });
    }

    @Test
    void scoreSubmissionValidatesNameAndRejectsSubmissionBeforeGameOver() throws Exception {
        GameSessionService session = new GameSessionService(new SettingsRepository(), new ScoreRepository());
        session.startGame(GameMode.NORMAL);
        AtomicInteger closed = new AtomicInteger();
        AtomicInteger saved = new AtomicInteger();
        onFx(() -> {
            Parent root = ScoreSubmit.create(session, closed::incrementAndGet, id -> saved.incrementAndGet());
            TextField input = node(root, "nameField", TextField.class);
            node(root, "submitButton", Button.class).fire();
            assertTrue(node(root, "errorLabel", Label.class).getText().contains("1~20"));
            input.setText("TEST_PLAYER");
            node(root, "submitButton", Button.class).fire();
            assertTrue(node(root, "errorLabel", Label.class).getText().contains("저장하지 못"));
            assertEquals(0, saved.get());
            node(root, "closeButton", Button.class).fire();
            assertEquals(1, closed.get());
            return null;
        });
    }

    @Test
    void mainMenuDisplaysSettingsAndScoreboardPopups() throws Exception {
        onFx(() -> {
            stage = new Stage();
            MainMenuUI.show(stage, UIResolution.Size.SMALL);
            Parent root = stage.getScene().getRoot();
            assertNotNull(node(root, "normalGameButton", Button.class));
            assertNotNull(node(root, "localGameButton", Button.class));
            assertNotNull(node(root, "p2pGameButton", Button.class));
            node(root, "settingButton", Button.class).fire();
            Parent popup = node(root, "settingPopup", Parent.class);
            node(root, "settingButton", Button.class).fire();
            assertSame(popup, node(root, "settingPopup", Parent.class));
            node(popup, "closeButton", Button.class).fire();
            assertNull(root.lookup("#settingPopup"));
            node(root, "scoreboardButton", Button.class).fire();
            Parent boardPopup = node(root, "scoreboardPopup", Parent.class);
            node(boardPopup, "closeButton", Button.class).fire();
            assertNull(root.lookup("#scoreboardPopup"));
            return null;
        });
    }

    @Test
    void playScreenCreatesBoardAndRespondsToPauseAndResume() throws Exception {
        onFx(() -> {
            stage = new Stage();
            PlayUI.show(stage, UIResolution.Size.SMALL, Difficulty.NORMAL, false);
            Scene scene = stage.getScene();
            Parent root = scene.getRoot();
            assertNotNull(root.lookup("#boardCell-0-0"));
            assertNotNull(root.lookup("#boardCell-19-9"));
            assertNotNull(node(root, "currentScore", Label.class));
            assertNotNull(node(root, "gameScoreGrid", javafx.scene.layout.GridPane.class));
            Event.fireEvent(root, pressed(KeyCode.P));
            Parent pause = node(root, "pauseOverlay", Parent.class);
            node(pause, "resumeButton", Button.class).fire();
            assertNull(root.lookup("#pauseOverlay"));
            // Stage.close는 PlayUI의 WindowEvent를 호출해 Timeline을 정리한다.
            return null;
        });
    }

    @Test
    void menuStartsItemGameWithChosenDifficulty() throws Exception {
        onFx(() -> {
            stage = new Stage();
            MainMenuUI.show(stage, UIResolution.Size.SMALL);
            Parent menu = stage.getScene().getRoot();
            node(menu, "normalGameButton", Button.class).fire();
            Parent setup = node(menu, "gameSetupPopup", Parent.class);
            node(setup, "hardDifficultyButton", ToggleButton.class).fire();
            node(setup, "itemModeButton", ToggleButton.class).fire();
            node(setup, "startButton", Button.class).fire();
            Parent gameScreen = stage.getScene().getRoot();
            assertNotNull(node(gameScreen, "currentScore", Label.class));
            assertEquals(Difficulty.HARD, new SettingsRepository().loadSettings().getDifficulty());
            assertNotNull(gameScreen.lookup("#boardCell-0-0"));
            return null;
        });
    }

    @Test
    void pauseMenuNavigatesBackToMainMenu() throws Exception {
        onFx(() -> {
            stage = new Stage();
            PlayUI.show(stage, UIResolution.Size.SMALL, Difficulty.NORMAL, false);
            Parent gameScreen = stage.getScene().getRoot();
            Event.fireEvent(gameScreen, pressed(KeyCode.P));
            Parent overlay = node(gameScreen, "pauseOverlay", Parent.class);
            node(overlay, "mainMenuButton", Button.class).fire();
            assertNotNull(node(stage.getScene().getRoot(), "normalGameButton", Button.class));
            assertNotSame(gameScreen, stage.getScene().getRoot());
            return null;
        });
    }

    @Nested
    class P2PTests {
        private final List<Peer> peers = new ArrayList<>();

        @AfterEach
        void closePeers() throws Exception {
            onFx(() -> {
                for (Peer peer : peers) {
                    peer.ui().close();
                    peer.stage().close();
                }
                return null;
            });
        }

        @Test
        void modeSelectionReadyAndRemoteRenderingUseRealSockets() throws Exception {
            List<Peer> pair = connectPeers();
            Peer host = pair.getFirst();
            Peer guest = pair.getLast();
            onFx(() -> {
                assertTrue(guest.node("itemModeButton1", ToggleButton.class).isDisabled());
                assertTrue(host.node("timeModeOnButton1", ToggleButton.class).isDisabled());
                host.click("itemModeButton");
                return null;
            });
            awaitFx("상대 로비에 아이템 모드 반영",
                () -> guest.node("itemModeButton", ToggleButton.class).isSelected());
            onFx(() -> {
                host.click("timeModeOnButton");
                return null;
            });
            awaitFx("아이템과 시간 모드 동시 반영", () ->
                host.bridge().network().getLobbyState().mode() == VersusMode.ITEM_TIMED
                && guest.bridge().network().getLobbyState().mode() == VersusMode.ITEM_TIMED
                && guest.node("itemModeButton", ToggleButton.class).isSelected()
                && guest.node("timeModeOnButton", ToggleButton.class).isSelected());
            readyPeers(host, guest);
            onFx(() -> {
                assertTrue(host.game().getItemMode());
                assertTrue(guest.game().getItemMode());
                assertTrue(host.node("timerLabel", Label.class).isVisible());
                assertEquals(120, host.bridge().network().getLobbyState().durationSeconds());
                Event.fireEvent(host.stage().getScene().getRoot(), pressed(KeyCode.P));
                assertFalse(host.game().getIsPaused());
                setField(guest.game(), "score", 321);
                Board board = (Board) field(guest.game(), "board");
                board.setCell(19, 9, new Cell('T'));
                guest.ui().afterGameUpdate(guest.game());
                return null;
            });
            awaitFx("상대 보드와 점수 표시", () ->
                host.node("player2ScorePane", Pane.class).getChildren().stream()
                    .anyMatch(child -> child instanceof Label label && "321".equals(label.getText()))
                && host.node("player2BoardPane", Pane.class).lookup("#boardCell-19-9")
                    .getUserData() instanceof Cell cell && cell.getType() == 'T');
            onFx(() -> {
                assertFalse(host.node("player2NextPane", Pane.class).getChildren().isEmpty());
                assertFalse(guest.node("player1BoardPane", Pane.class).getChildren().isEmpty());
                return null;
            });
        }

        @Test
        void attacksTravelThroughBridgeAndApplyOnce() throws Exception {
            List<Peer> pair = connectPeers();
            Peer host = pair.getFirst();
            Peer guest = pair.getLast();
            readyPeers(host, guest);
            onFx(() -> {
                Board outgoing = new Board(2, Game.COLS);
                for (int row = 0; row < 2; row++) {
                    for (int col = 1; col < Game.COLS; col++) {
                        outgoing.setCell(row, col, new Cell(Game.ATTACK_CELL));
                    }
                }
                setField(host.game(), "attackLines", outgoing);
                host.ui().afterLinesCleared(host.game());
                host.ui().afterLinesCleared(host.game());
                return null;
            });
            awaitFx("공격 수신", () ->
                guest.bridge().queuedRemoteAttacks() > 0 || attackCells(guest.game()) == 18);
            onFx(() -> {
                guest.ui().beforeGameUpdate(guest.game());
                assertEquals(18, attackCells(guest.game()));
                guest.ui().beforeGameUpdate(guest.game());
                assertEquals(18, attackCells(guest.game()));
                guest.ui().afterGameUpdate(guest.game());
                return null;
            });
            awaitFx("상대 공격 대기열 표시",
                () -> host.node("player2StatusPane", Pane.class).getChildren().size() == 18);
        }

        @Test
        void hostConfirmsGameOverAndBothPeersCanRematch() throws Exception {
            List<Peer> pair = connectPeers();
            Peer host = pair.getFirst();
            Peer guest = pair.getLast();
            readyPeers(host, guest);
            Game firstHostGame = onFx(host::game);
            onFx(() -> {
                setField(host.game(), "score", 100);
                setField(guest.game(), "score", 200);
                host.ui().afterGameUpdate(host.game());
                guest.ui().afterGameUpdate(guest.game());
                guest.game().gameover();
                guest.ui().onLocalGameOver(guest.game());
                return null;
            });
            awaitFx("양측 결과 화면", () -> host.phase("RESULT") && guest.phase("RESULT"));
            onFx(() -> {
                assertEquals("1ST : PLAYER 1", host.node("firstPlaceLabel", Label.class).getText());
                assertEquals(host.node("firstScoreLabel", Label.class).getText(),
                    guest.node("firstScoreLabel", Label.class).getText());
                assertTrue(goldRow(host.node("firstPlaceLabel", Label.class)));
                assertFalse(goldRow(host.node("secondPlaceLabel", Label.class)));
                assertFalse(goldRow(guest.node("firstPlaceLabel", Label.class)));
                assertTrue(goldRow(guest.node("secondPlaceLabel", Label.class)));
                host.click("startButton");
                guest.click("startButton");
                return null;
            });
            awaitFx("재대전 로비", () -> host.phase("LOBBY") && guest.phase("LOBBY"));
            onFx(() -> {
                assertFalse(host.node("itemModeButton1", ToggleButton.class).isSelected());
                assertFalse(guest.node("timeModeOnButton1", ToggleButton.class).isSelected());
                return null;
            });
            readyPeers(host, guest);
            onFx(() -> {
                assertNotSame(firstHostGame, host.game());
                return null;
            });
        }

        @Test
        void timedMatchFinishesOnHostAndSharesScores() throws Exception {
            List<Peer> pair = connectPeers();
            Peer host = pair.getFirst();
            Peer guest = pair.getLast();
            onFx(() -> {
                host.click("timeModeOnButton");
                return null;
            });
            awaitFx("시간 모드 동기화",
                () -> guest.bridge().network().getLobbyState().mode() == VersusMode.TIMED);
            readyPeers(host, guest);
            onFx(() -> {
                setField(host.game(), "score", 500);
                setField(guest.game(), "score", 200);
                host.ui().afterGameUpdate(host.game());
                guest.ui().afterGameUpdate(guest.game());
                return null;
            });
            awaitFx("종료 전 상대 점수 수신", () ->
                (int) field(host.coordinator(), "remoteScore") == 200);
            onFx(() -> {
                setField(host.coordinator(), "matchStartNanos", System.nanoTime() - TimeUnit.SECONDS.toNanos(121));
                return null;
            });
            awaitFx("시간 만료 결과 동기화", () -> host.phase("RESULT") && guest.phase("RESULT"));
            onFx(() -> {
                assertEquals("Score : 500", host.node("firstScoreLabel", Label.class).getText());
                assertEquals("Score : 500", guest.node("firstScoreLabel", Label.class).getText());
                assertEquals("Score : 200", guest.node("secondScoreLabel", Label.class).getText());
                return null;
            });
        }

        @Test
        void disconnectPausesGameAndWaitsBeforeReturningJoin() throws Exception {
            Peer host = openFromMainMenu(null, true), guest = openFromMainMenu(null, false);
            onFx(() -> { host.click("startButton"); guest.click("startButton"); return null; });
            awaitFx("실제 메뉴에서 로비 진입", () -> host.phase("LOBBY") && guest.phase("LOBBY"));
            readyPeers(host, guest);
            onFx(() -> {
                guest.ui().close();
                return null;
            });
            awaitFx("연결 끊김 오류 화면", () -> host.phase("ERROR"));
            onFx(() -> {
                assertTrue(host.game().getIsPaused());
                assertFalse(host.node("okButton", Button.class).isVisible());
                assertFalse(host.node("closeButton", Button.class).isVisible());
                return null;
            });
            awaitFx("오류 대기 후 확인 버튼 표시",
                () -> host.node("okButton", Button.class).isVisible());
            onFx(() -> {
                host.click("okButton");
                assertTrue(host.phase("CLOSED"));
                assertTrue(host.node("serverModeButton", ToggleButton.class).isSelected());
                assertFalse(host.node("startButton", Button.class).isDisabled());
                return null;
            });
            Peer nextHost = openFromMainMenu(host.stage(), true), nextGuest = createPeer(false);
            onFx(() -> { nextHost.click("startButton"); nextGuest.click("startButton"); return null; });
            awaitFx("단절 복귀 후 재접속", () -> nextHost.phase("LOBBY") && nextGuest.phase("LOBBY"));
        }

        @Test
        void failedJoinAllowsConnectionRetry() throws Exception {
            Peer guest = createPeer(false);
            onFx(() -> {
                guest.click("startButton");
                return null;
            });
            awaitFx("실패 후 재접속 허용",
                () -> guest.phase("JOIN") && !guest.node("startButton", Button.class).isDisabled());
            Peer host = createPeer(true);
            onFx(() -> {
                host.click("startButton");
                guest.click("startButton");
                return null;
            });
            awaitFx("재접속 성공", () -> guest.phase("LOBBY") && host.phase("LOBBY"));
        }

        @Test
        void reportedLagKeepsBothGamesPlaying() throws Exception {
            List<Peer> pair = connectPeers();
            Peer host = pair.getFirst();
            Peer guest = pair.getLast();
            readyPeers(host, guest);
            onFx(() -> {
                long[] rtts = {0, 99, 100, 199, 200, 700, 99, -1};
                Color[] colors = {Color.BLUE, Color.BLUE, Color.YELLOW, Color.YELLOW,
                    Color.RED, Color.RED, Color.BLUE, Color.BLUE};
                for (int i = 0; i < rtts.length; i++) {
                    host.ui().onMatchStatus(100, rtts[i]);
                    assertEquals(colors[i], host.node("networkQualityLabel", Label.class).getTextFill());
                }
                host.ui().onMatchStatus(100, 700);
                guest.ui().onMatchStatus(100, 700);
                return null;
            });
            onFx(() -> {
                assertTrue(host.phase("PLAYING"));
                assertTrue(guest.phase("PLAYING"));
                assertTrue(host.bridge().network().isConnected());
                assertFalse(host.game().getIsPaused());
                assertFalse(guest.game().getIsPaused());
                assertTrue(host.node("networkQualityLabel", Label.class).getText().contains("700"));
                assertNull(host.stage().getScene().lookup("#okButton"));
                return null;
            });
        }

        @Test
        void p2pResultHighlightsOwnRowForWinsLossesAndDraws() throws Exception {
            onFx(() -> {
                for (Result.Winner winner : Result.Winner.values()) {
                    for (boolean server : new boolean[] {true, false}) {
                        Parent result = Result.createP2P(winner, 100, 200, server, () -> {}, () -> {});
                        new Scene(result);
                        result.applyCss();
                        for (String id : List.of("firstPlaceLabel", "secondPlaceLabel")) {
                            Label place = node(result, id, Label.class);
                            boolean mine = place.getText().endsWith(server ? "PLAYER 1" : "PLAYER 2");
                            assertEquals(mine, goldRow(place), winner + " server=" + server + " " + id);
                        }
                    }
                    Parent local = Result.create(winner, 100, 200, () -> {}, () -> {});
                    new Scene(local);
                    local.applyCss();
                    assertFalse(goldRow(node(local, "firstPlaceLabel", Label.class)));
                    assertFalse(goldRow(node(local, "secondPlaceLabel", Label.class)));
                }
                return null;
            });
        }

        @Test
        void realKeyboardInputReachesOpponentWithin200Millis() throws Exception {
            List<Peer> pair = connectPeers();
            Peer host = pair.getFirst(), guest = pair.getLast();
            readyPeers(host, guest);
            long worst = 0;
            for (KeyCode key : List.of(KeyCode.LEFT, KeyCode.RIGHT, KeyCode.LEFT, KeyCode.RIGHT)) {
                String before = onFx(() -> boardSignature(host.game().getDisplayBoard()));
                long started = System.nanoTime();
                String expected = onFx(() -> {
                    Event.fireEvent(host.stage().getScene().getRoot(), pressed(key));
                    return boardSignature(host.game().getDisplayBoard());
                });
                assertNotEquals(before, expected, "실제 키 입력이 Core 보드를 변경해야 한다");
                awaitFx("실제 키 입력의 상대 화면 반영",
                    () -> expected.equals(renderedSignature(guest.node("player1BoardPane", Pane.class))));
                long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
                worst = Math.max(worst, elapsed);
                assertTrue(elapsed <= 200, "로컬 TCP 상대 표시 지연: " + elapsed + " ms");
            }
            System.out.println("PR97_REAL_INPUT samples=4 worst_ms=" + worst);
        }

        @Test
        void everyModeCanStartFinishAndRematch() throws Exception {
            List<Peer> pair = connectPeers();
            Peer host = pair.getFirst(), guest = pair.getLast();
            boolean[][] modes = {{false, false}, {true, false}, {false, true}, {true, true}};
            for (boolean[] mode : modes) {
                onFx(() -> {
                    host.click(mode[0] ? "itemModeButton" : "normalModeButton");
                    host.click(mode[1] ? "timeModeOnButton" : "timeModeOffButton");
                    return null;
                });
                awaitFx("선택 모드 동기화", () ->
                    guest.coordinator().network().getLobbyState().mode() == VersusMode.fromFlags(mode[0], mode[1]));
                readyPeers(host, guest);
                onFx(() -> {
                    assertEquals(mode[0], host.game().getItemMode());
                    assertEquals(mode[0], guest.game().getItemMode());
                    assertEquals(mode[1], host.node("timerLabel", Label.class).isVisible());
                    assertEquals(mode[1], guest.node("timerLabel", Label.class).isVisible());
                    guest.game().gameover();
                    guest.ui().onLocalGameOver(guest.game());
                    return null;
                });
                awaitFx("모드별 양측 결과", () -> host.phase("RESULT") && guest.phase("RESULT"));
                onFx(() -> { host.click("startButton"); guest.click("startButton"); return null; });
                awaitFx("모드별 재대전 로비", () -> host.phase("LOBBY") && guest.phase("LOBBY")
                    && !host.node("itemModeButton1", ToggleButton.class).isSelected()
                    && !guest.node("timeModeOnButton1", ToggleButton.class).isSelected());
            }
            System.out.println("PR97_MODES NORMAL ITEM TIMED ITEM_TIMED start/result/rematch passed");
        }

        @Test
        void mainMenuEntryResultAndReentryWork() throws Exception {
            Peer host = openFromMainMenu(null, true), guest = openFromMainMenu(null, false);
            onFx(() -> { host.click("startButton"); guest.click("startButton"); return null; });
            awaitFx("실제 메뉴에서 로비 진입", () -> host.phase("LOBBY") && guest.phase("LOBBY")
                && guest.coordinator().network().getLobbyState().mode() == VersusMode.NORMAL);
            readyPeers(host, guest);
            onFx(() -> { guest.game().gameover(); guest.ui().onLocalGameOver(guest.game()); return null; });
            awaitFx("실제 메뉴 경기 결과", () -> host.phase("RESULT") && guest.phase("RESULT"));
            onFx(() -> {
                host.click("backButton"); guest.click("closeButton");
                assertTrue(host.phase("CLOSED")); assertTrue(guest.phase("CLOSED"));
                assertNotNull(host.node("p2pGameButton", Button.class));
                assertNotNull(guest.node("p2pGameButton", Button.class));
                return null;
            });
            Peer nextHost = openFromMainMenu(host.stage(), true);
            Peer nextGuest = openFromMainMenu(guest.stage(), false);
            onFx(() -> { nextHost.click("startButton"); nextGuest.click("startButton"); return null; });
            awaitFx("메뉴 재진입 후 재접속", () -> nextHost.phase("LOBBY") && nextGuest.phase("LOBBY"));
            System.out.println("PR97_MAIN_MENU entry/play/result/Back/X/reentry/reconnect passed");
        }

        @Test
        void realNetworkDelayKeepsPlayingAndTimeoutShowsError() throws Exception {
            Peer host = createPeer(true), guest = createPeer(false);
            try (DelayRelay relay = new DelayRelay(P2PUiCoordinator.DEFAULT_PORT)) {
                onFx(() -> {
                    setField(guest.coordinator(), "port", relay.port());
                    host.click("startButton"); guest.click("startButton"); return null;
                });
                awaitFx("릴레이를 통한 실제 접속", () -> host.phase("LOBBY") && guest.phase("LOBBY")
                    && guest.coordinator().network().getLobbyState().mode() == VersusMode.NORMAL);
                readyPeers(host, guest);
                relay.delayMillis = 350;
                awaitFx("실제 왕복 지연 증가", () ->
                    host.coordinator().network().getLastRttMillis() >= 600
                    && guest.coordinator().network().getLastRttMillis() >= 600);
                awaitFx("실제 RTT의 양측 화면 표시", () ->
                    displayedRtt(host) >= 600 && displayedRtt(guest) >= 600);
                onFx(() -> {
                    assertTrue(host.phase("PLAYING")); assertTrue(guest.phase("PLAYING"));
                    assertFalse(host.game().getIsPaused()); assertFalse(guest.game().getIsPaused());
                    assertNull(host.stage().getScene().lookup("#okButton"));
                    System.out.println("PR97_DELAY rtt_ms=" + host.coordinator().network().getLastRttMillis()
                        + " phase=PLAYING paused=false label=" + host.node("networkQualityLabel", Label.class).getText());
                    return null;
                });
                relay.delayMillis = 0;
                awaitFx("지연 회복", () -> host.coordinator().network().getLastRttMillis() < 200
                    && displayedRtt(host) >= 0 && displayedRtt(host) < 200);
                onFx(() -> {
                    assertTrue(host.phase("PLAYING")); assertFalse(host.game().getIsPaused()); return null;
                });
                relay.stalled = true;
                long stalledAt = System.nanoTime();
                awaitFx("실제 무응답에 따른 양측 오류", () -> host.phase("ERROR") && guest.phase("ERROR"));
                long timeoutMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - stalledAt);
                onFx(() -> {
                    assertFalse(host.coordinator().network().isConnected());
                    assertTrue(host.game().getIsPaused()); assertTrue(guest.game().getIsPaused());
                    assertFalse(host.node("okButton", Button.class).isVisible());
                    return null;
                });
                awaitFx("단절 오류 5초 후 확인", () -> host.node("okButton", Button.class).isVisible()
                    && guest.node("okButton", Button.class).isVisible());
                onFx(() -> {
                    host.click("okButton"); guest.click("okButton");
                    assertTrue(host.phase("CLOSED")); assertTrue(guest.phase("CLOSED"));
                    assertTrue(host.node("serverModeButton", ToggleButton.class).isSelected());
                    assertTrue(guest.node("serverModeButton", ToggleButton.class).isSelected());
                    assertFalse(host.node("startButton", Button.class).isDisabled());
                    assertFalse(guest.node("startButton", Button.class).isDisabled());
                    return null;
                });
                System.out.println("PR97_TIMEOUT after_ms=" + timeoutMs + " error/paused/wait/confirm passed");
            }
        }

        private Peer openFromMainMenu(Stage reuse, boolean server) throws Exception {
            Peer result = onFx(() -> {
                Stage peerStage = reuse;
                if (peerStage == null) {
                    peerStage = new Stage(); peerStage.setX(-10000); peerStage.setY(-10000);
                    MainMenuUI.show(peerStage, UIResolution.Size.SMALL);
                }
                Parent root = peerStage.getScene().getRoot();
                node(root, "p2pGameButton", Button.class).fire();
                if (!server) node(root, "clientModeButton", ToggleButton.class).fire();
                node(root, "serverIpField", TextField.class).setText("127.0.0.1");
                Object handler = node(root, "startButton", Button.class).getOnAction();
                for (Field captured : handler.getClass().getDeclaredFields()) {
                    if (captured.getType() == P2PGame.class) {
                        captured.setAccessible(true);
                        return new Peer(peerStage, (P2PGame) captured.get(handler));
                    }
                }
                throw new AssertionError("실제 메뉴의 P2P 컨트롤러를 찾지 못함");
            });
            peers.add(result);
            return result;
        }

        private String boardSignature(Cell[][] cells) {
            StringBuilder value = new StringBuilder();
            for (Cell[] row : cells) for (Cell cell : row)
                value.append(cell.isEmpty() ? '.' : cell.getType());
            return value.toString();
        }

        private long displayedRtt(Peer peer) {
            String digits = peer.node("networkQualityLabel", Label.class).getText().replaceAll("[^0-9]", "");
            return digits.isEmpty() ? -1 : Long.parseLong(digits);
        }

        private String renderedSignature(Pane board) {
            StringBuilder value = new StringBuilder();
            for (int row = 0; row < Game.ROWS; row++) for (int col = 0; col < Game.COLS; col++) {
                Cell cell = (Cell) board.lookup("#boardCell-" + row + "-" + col).getUserData();
                value.append(cell.isEmpty() ? '.' : cell.getType());
            }
            return value.toString();
        }

        private static final class DelayRelay implements AutoCloseable {
            private final ServerSocket listener;
            private final java.util.concurrent.ScheduledExecutorService forward =
                java.util.concurrent.Executors.newSingleThreadScheduledExecutor(task -> {
                    Thread worker = new Thread(task, "pr97-delay-forward"); worker.setDaemon(true); return worker;
                });
            private volatile java.net.Socket client, server;
            private volatile boolean closed, stalled;
            private volatile int delayMillis;

            DelayRelay(int targetPort) throws Exception {
                listener = new ServerSocket(0);
                Thread accept = new Thread(() -> {
                    try {
                        client = listener.accept();
                        server = new java.net.Socket("127.0.0.1", targetPort);
                        client.setTcpNoDelay(true); server.setTcpNoDelay(true);
                        pump(client, server); pump(server, client);
                    } catch (Exception failure) { if (!closed) throw new RuntimeException(failure); }
                }, "pr97-delay-accept");
                accept.setDaemon(true); accept.start();
            }

            int port() { return listener.getLocalPort(); }

            private void pump(java.net.Socket source, java.net.Socket target) throws Exception {
                java.io.DataInputStream input = new java.io.DataInputStream(source.getInputStream());
                java.io.DataOutputStream output = new java.io.DataOutputStream(target.getOutputStream());
                Thread reader = new Thread(() -> {
                    try {
                        while (!closed) {
                            var message = seoultech.se.tetris.infra.network.MessageCodec.read(input);
                            if (stalled) continue;
                            forward.schedule(() -> {
                                if (closed || stalled) return;
                                try { seoultech.se.tetris.infra.network.MessageCodec.write(output, message); }
                                catch (Exception ignored) { }
                            }, delayMillis, TimeUnit.MILLISECONDS);
                        }
                    } catch (Exception ignored) { }
                }, "pr97-delay-read");
                reader.setDaemon(true); reader.start();
            }

            @Override public void close() throws Exception {
                closed = true; listener.close(); forward.shutdownNow();
                if (client != null) client.close();
                if (server != null) server.close();
            }
        }

        private Peer createPeer(boolean server) throws Exception {
            Peer peer = onFx(() -> {
                FXMLLoader loader = new FXMLLoader(P2PGame.class.getResource("fxml/P2PGame.fxml"));
                Pane join = loader.load();
                ToggleButton host = (ToggleButton) loader.getNamespace().get("serverModeButton");
                ToggleButton guest = (ToggleButton) loader.getNamespace().get("clientModeButton");
                ToggleGroup roles = new ToggleGroup();
                host.setToggleGroup(roles);
                guest.setToggleGroup(roles);
                (server ? host : guest).setSelected(true);
                ((TextField) loader.getNamespace().get("serverIpField")).setText("127.0.0.1");
                Pane menu = new Pane();
                Label main = new Label("Main");
                main.setId("testMainMenu");
                StackPane overlay = new StackPane(join);
                menu.getChildren().addAll(main, overlay);
                Stage peerStage = new Stage();
                peerStage.setX(-10000);
                peerStage.setY(-10000);
                peerStage.setScene(new Scene(new StackPane(menu), 600, 500));
                peerStage.show();
                return new Peer(peerStage, P2PGame.bindJoin(peerStage, UIResolution.Size.SMALL,
                    menu, overlay, join, loader.getNamespace()));
            });
            peers.add(peer);
            return peer;
        }

        private List<Peer> connectPeers() throws Exception {
            Peer host = createPeer(true);
            Peer guest = createPeer(false);
            onFx(() -> {
                host.click("startButton");
                guest.click("startButton");
                return null;
            });
            awaitFx("접속과 기본 모드 동기화", () ->
                host.phase("LOBBY") && guest.phase("LOBBY")
                && host.bridge().network().getLobbyState().mode() == VersusMode.NORMAL
                && guest.bridge().network().getLobbyState().mode() == VersusMode.NORMAL);
            return List.of(host, guest);
        }

        private void readyPeers(Peer host, Peer guest) throws Exception {
            onFx(() -> {
                host.click("itemModeButton1");
                guest.click("timeModeOnButton1");
                return null;
            });
            awaitFx("양측 Ready 후 경기 시작", () ->
                host.phase("PLAYING") && guest.phase("PLAYING")
                && host.game() != null && guest.game() != null);
        }

        private void awaitFx(String message, Callable<Boolean> condition) throws Exception {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (System.nanoTime() < deadline) {
                if (onFx(condition)) {
                    return;
                }
                TimeUnit.MILLISECONDS.sleep(25);
            }
            fail(message);
        }

        private Object field(Object target, String name) throws Exception {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        }

        private void setField(Object target, String name, Object value) throws Exception {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        }

        private int attackCells(Game game) {
            int count = 0;
            for (Cell[] row : game.getAttackedLines()) {
                for (Cell cell : row) {
                    if (!cell.isEmpty()) {
                        count++;
                    }
                }
            }
            return count;
        }

        private boolean goldRow(Label place) {
            Pane row = (Pane) place.getParent();
            return row.getBackground().getFills().getFirst().getFill() instanceof LinearGradient fill
                && fill.getStops().getFirst().getColor().equals(Color.web("#FFF06A"));
        }

        private record Peer(Stage stage, P2PGame ui) {
            <T extends javafx.scene.Node> T node(String id, Class<T> type) {
                Parent root = stage.getScene().getRoot();
                root.applyCss();
                root.layout();
                return UIIntegrationTest.node(root, id, type);
            }

            void click(String id) {
                node(id, ButtonBase.class).fire();
            }

            boolean phase(String name) throws Exception {
                return readField("phase").toString().equals(name);
            }

            Game game() throws Exception {
                Object view = readField("gameUi");
                if (view == null) return null;
                Field gameField = MultiPlayUI.class.getDeclaredField("battleGame");
                gameField.setAccessible(true);
                return (Game) gameField.get(view);
            }

            P2PGameBridge bridge() throws Exception {
                Field bridgeField = P2PUiCoordinator.class.getDeclaredField("bridge");
                bridgeField.setAccessible(true);
                return (P2PGameBridge) bridgeField.get(coordinator());
            }

            P2PUiCoordinator coordinator() throws Exception {
                return (P2PUiCoordinator) readField("infra");
            }

            private Object readField(String name) throws Exception {
                Field field = P2PGame.class.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(ui);
            }
        }
    }

}
