package seoultech.se.tetris.ui;

import java.io.IOException;
import java.util.Map;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.event.EventHandler;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;
import javafx.util.Duration;
import seoultech.se.tetris.game.Cell;
import seoultech.se.tetris.game.Game;
import seoultech.se.tetris.infra.integration.GameSnapshotAdapter;
import seoultech.se.tetris.infra.integration.P2PGameBridge;
import seoultech.se.tetris.infra.network.GameStateSnapshot;
import seoultech.se.tetris.infra.network.LobbyPhase;
import seoultech.se.tetris.infra.network.LobbyState;
import seoultech.se.tetris.infra.network.NetworkListener;
import seoultech.se.tetris.infra.network.PeerRole;
import seoultech.se.tetris.infra.network.VersusMode;

/** Core의 게임 진행과 Infra의 통신을 연결하고 P2P 화면 전환을 담당한다. */
public final class P2PGame implements NetworkListener, AutoCloseable {
    private static final int DEFAULT_PORT = 7777;
    private static final String ABORTED = "UI_ABORT";
    private enum Phase { JOIN, CONNECTING, LOBBY, PLAYING, RESULT, ERROR, CLOSED }
    private final Stage stage;
    private final UIResolution.Size resolution;
    private final Pane menuRoot;
    private final Scene menuScene;
    private final ToggleButton serverButton;
    private final ToggleButton clientButton;
    private final TextField ipField;
    private final CheckBox recentIpButton;
    private final Button connectButton;
    private final Label loadingLabel = new Label();
    private final Timeline loading = new Timeline();
    private final Timeline statusClock = new Timeline();
    private final P2PGameBridge bridge;
    private final int port;
    private final EventHandler<WindowEvent> onHidden = e -> close();
    private Pane overlay;
    private P2PLobby lobby;
    private P2PError error;
    private MultiPlayUI gameUi;
    private Phase phase = Phase.JOIN;
    private boolean server;
    private boolean connected;
    private boolean serverReady;
    private boolean clientReady;
    private boolean itemMode;
    private boolean timeMode;
    private String recentIp;
    private String beforeRecent = "";
    private int dots;
    private VersusMode selectedMode;
    private Game localGame;
    private GameStateSnapshot remoteState;
    private long matchDeadline;

    private P2PGame(Stage stage, UIResolution.Size resolution, Pane menuRoot,
            Pane overlay, Pane joinRoot, Map<String, Object> nodes, int port) {
        this.stage = stage; this.resolution = resolution; this.menuRoot = menuRoot;
        this.menuScene = stage.getScene(); this.overlay = overlay;
        this.port = port;
        serverButton = (ToggleButton) nodes.get("serverModeButton");
        clientButton = (ToggleButton) nodes.get("clientModeButton");
        ipField = (TextField) nodes.get("serverIpField");
        recentIpButton = (CheckBox) nodes.get("recentIpCheckBox");
        connectButton = (Button) nodes.get("startButton");
        loadingLabel.setId("p2pLoadingLabel");
        loadingLabel.setLayoutX(83); loadingLabel.setLayoutY(278); loadingLabel.setPrefWidth(434);
        loadingLabel.setStyle("-fx-text-fill: #10204A; -fx-font-size: 12px;");
        joinRoot.getChildren().add(loadingLabel);
        loading.getKeyFrames().add(new KeyFrame(Duration.seconds(1), e -> {
            dots = dots % 3 + 1;
            loadingLabel.setText("Loading " + ".".repeat(dots));
        }));
        loading.setCycleCount(Animation.INDEFINITE);
        connectButton.setDisable(false);
        connectButton.setOnAction(e -> requestConnect());
        ((Button) nodes.get("backButton")).setOnAction(e -> returnToMain());
        ((Button) nodes.get("closeButton")).setOnAction(e -> returnToMain());
        recentIpButton.setOnAction(e -> {
            if (recentIpButton.isSelected()) {
                beforeRecent = ipField.getText(); ipField.setText(recentIp);
            } else ipField.setText(beforeRecent);
        });
        ipField.textProperty().addListener((o, old, value) -> {
            if (recentIpButton.isSelected() && !value.equals(recentIp)) recentIpButton.setSelected(false);
        });
        bridge = new P2PGameBridge(this, error -> onError("게임 상태 전송 실패", error));
        bridge.startAutoPublishing();
        var recentIps = bridge.network().getRecentIps();
        updateRecentIp(recentIps.isEmpty() ? null : recentIps.getFirst());
        statusClock.getKeyFrames().add(new KeyFrame(Duration.millis(250), e -> updateMatchStatus()));
        statusClock.setCycleCount(Animation.INDEFINITE);
        statusClock.play();
        stage.addEventHandler(WindowEvent.WINDOW_HIDDEN, onHidden);
    }

    public static P2PGame bindJoin(Stage stage, UIResolution.Size resolution,
            Pane menuRoot, Pane overlay, Pane joinRoot, Map<String, Object> nodes) {
        return bindJoin(stage, resolution, menuRoot, overlay, joinRoot, nodes, DEFAULT_PORT);
    }

    static P2PGame bindJoin(Stage stage, UIResolution.Size resolution,
            Pane menuRoot, Pane overlay, Pane joinRoot, Map<String, Object> nodes, int port) {
        return new P2PGame(stage, resolution, menuRoot, overlay, joinRoot, nodes, port);
    }

    private void requestConnect() {
        if (phase != Phase.JOIN) return;
        server = serverButton.isSelected();
        String ip = ipField.getText().trim();
        if (!server && ip.isBlank()) {
            loadingLabel.setText("서버 IP를 입력해 주세요."); ipField.requestFocus(); return;
        }
        phase = Phase.CONNECTING;
        setConnecting(true);
        try {
            if (server) bridge.network().host(port);
            else bridge.network().join(ip, port).exceptionally(error -> {
                onConnectionFailed("서버 접속 실패");
                return null;
            });
        } catch (IOException | RuntimeException ex) {
            onConnectionFailed(ex.getMessage());
        }
    }

    public void onRecentIpLoaded(String ip) { dispatch(() -> updateRecentIp(ip)); }
    private void updateRecentIp(String ip) {
        recentIp = ip == null || ip.isBlank() ? null : ip;
        recentIpButton.setSelected(false);
        recentIpButton.setText("Recent IP : " + (recentIp == null ? "없음" : recentIp));
        recentIpButton.setDisable(recentIp == null || phase == Phase.CONNECTING);
    }
    private void setConnecting(boolean value) {
        serverButton.setDisable(value); clientButton.setDisable(value); ipField.setDisable(value);
        recentIpButton.setDisable(value || recentIp == null); connectButton.setDisable(value);
        loading.stop();
        if (value) {
            dots = 1; loadingLabel.setText("Loading ."); loading.playFromStart();
        } else loadingLabel.setText("");
    }

    public void onConnected() {
        dispatch(() -> {
            if (phase != Phase.CONNECTING) return;
            connected = true; setConnecting(false); showLobby();
            if (server && bridge.network().getLobbyState().mode() == null)
                bridge.network().selectMode(VersusMode.NORMAL);
        });
    }
    public void onConnectionFailed(String reason) {
        dispatch(() -> {
            if (phase != Phase.CONNECTING) return;
            bridge.network().stop();
            connected = false; phase = Phase.JOIN; setConnecting(false);
            loadingLabel.setText(reason);
        });
    }
    public void onLobbyState(boolean peerConnected, boolean hostReady, boolean guestReady,
            boolean itemMode, boolean timeMode) {
        dispatch(() -> {
            connected = peerConnected; serverReady = hostReady; clientReady = guestReady;
            this.itemMode = itemMode; this.timeMode = timeMode;
            if (phase == Phase.LOBBY && lobby != null)
                lobby.updateState(connected, serverReady, clientReady, itemMode, timeMode, selectedMode != null);
        });
    }
    @Override public void onLobbyChanged(LobbyState state) {
        dispatch(() -> {
            // FX 대기 중 새 상태가 확정될 수 있으므로 최신 Infra 상태를 표시한다.
            LobbyState current = bridge.network().getLobbyState();
            selectedMode = current.mode();
            boolean hostReady = current.role() == PeerRole.HOST ? current.localReady() : current.remoteReady();
            boolean guestReady = current.role() == PeerRole.CLIENT ? current.localReady() : current.remoteReady();
            onLobbyState(bridge.network().isConnected(), hostReady, guestReady,
                current.mode() == VersusMode.ITEM, current.mode() == VersusMode.TIMED);
        });
    }
    private void showLobby() throws IOException {
        if (!connected) { returnToMain(); return; }
        stopGameView();
        lobby = new P2PLobby(server, this::requestReady, this::requestMode,
            this::requestStart, this::returnToMain);
        lobby.updateState(connected, serverReady, clientReady, itemMode, timeMode, selectedMode != null);
        showPopup(menuRoot, lobby.getRoot());
        stage.setScene(menuScene); stage.sizeToScene(); phase = Phase.LOBBY;
    }
    private void requestReady(boolean ready) {
        if (!connected || phase != Phase.LOBBY || selectedMode == null) return;
        try { bridge.network().setReady(ready); }
        catch (RuntimeException ex) { onNetworkError(ex.getMessage()); }
    }
    private void requestMode(boolean selectedItem, boolean selectedTime) {
        if (!server || !connected || phase != Phase.LOBBY) return;
        // Infra 모드는 단일 선택이다. 새로 켠 옵션을 우선하고 반대 옵션은 통지로 해제한다.
        VersusMode mode = selectedItem && !itemMode ? VersusMode.ITEM
            : selectedTime && !timeMode ? VersusMode.TIMED
            : selectedItem ? VersusMode.ITEM : selectedTime ? VersusMode.TIMED : VersusMode.NORMAL;
        try { bridge.network().selectMode(mode); }
        catch (RuntimeException ex) { onNetworkError(ex.getMessage()); }
    }
    private void requestStart() {
        if (server) requestReady(true);
    }

    @Override public void onMatchStarted(VersusMode mode, int durationSeconds) {
        onMatchStarted(mode == VersusMode.ITEM, mode == VersusMode.TIMED, durationSeconds);
    }

    public void onMatchStarted(boolean selectedItem, boolean selectedTime, int durationSeconds) {
        dispatch(() -> {
            if (!connected || phase != Phase.LOBBY) return;
            localGame = null; remoteState = null;
            matchDeadline = System.nanoTime() + durationSeconds * 1_000_000_000L;
            removePopup(); itemMode = selectedItem; timeMode = selectedTime; phase = Phase.PLAYING;
            gameUi = MultiPlayUI.showP2P(stage, resolution, server, itemMode, timeMode,
                durationSeconds, this);
        });
    }
    public void onOpponentState(Cell[][] board, Cell[][] next, int score, Cell[][] pendingAttack) {
        // Cell은 불변 객체다. runLater 전에 행 배열을 복사한다.
        Cell[][] boardCopy = copy(board); Cell[][] nextCopy = copy(next); Cell[][] pendingCopy = copy(pendingAttack);
        dispatch(() -> {
            if (phase == Phase.PLAYING && gameUi != null)
                gameUi.updateOpponent(boardCopy, nextCopy, score, pendingCopy);
        });
    }
    public void onMatchStatus(int remainingSeconds, long rttMillis) {
        dispatch(() -> {
            if (phase == Phase.PLAYING && gameUi != null)
                gameUi.updateP2PStatus(remainingSeconds, rttMillis);
        });
    }

    @Override public void onRemoteGameState(GameStateSnapshot state) {
        dispatch(() -> {
            if (phase != Phase.PLAYING || gameUi == null) return;
            remoteState = state;
            gameUi.updateOpponent(GameSnapshotAdapter.decodeBoard(state), GameSnapshotAdapter.decodeNext(state),
                state.score(), GameSnapshotAdapter.decodePendingAttacks(state),
                GameSnapshotAdapter.decodeDeleteWaitingCells(state));
            finishIfNecessary();
        });
    }

    private void updateMatchStatus() {
        if (phase != Phase.PLAYING || gameUi == null) return;
        gameUi.updateP2PStatus(remainingSeconds(), bridge.network().getLastRttMillis(),
            bridge.network().getLobbyState().lagging());
        finishIfNecessary();
    }

    private int remainingSeconds() {
        return timeMode ? (int) Math.max(0, (matchDeadline - System.nanoTime() + 999_999_999L) / 1_000_000_000L) : 0;
    }

    // 아래 세 메서드는 기존 PlayUI의 게임 업데이트 스레드에서 호출된다.
    void beforeGameUpdate(Game game) {
        if (phase != Phase.PLAYING || !connected) return;
        localGame = game;
        bridge.applyReceivedAttacks(game);
    }
    void afterGameUpdate(Game game) {
        if (phase != Phase.PLAYING) return;
        localGame = game;
        bridge.captureLocalGame(game);
        bridge.flushOutgoingAttacks();
        finishIfNecessary();
    }
    void afterLinesCleared(Game game) {
        if (phase != Phase.PLAYING) return;
        bridge.afterDeleteCells(game);
    }
    void onLocalGameOver(Game game) {
        if (phase != Phase.PLAYING) return;
        localGame = game;
        bridge.captureLocalGame(game);
        bridge.network().sendGameState(bridge.getLocalSnapshot());
        finishIfNecessary();
    }

    private void finishIfNecessary() {
        if (!server || phase != Phase.PLAYING || gameUi == null || localGame == null || remoteState == null
                || bridge.network().getLobbyState().phase() != LobbyPhase.PLAYING) return;
        Result.Winner winner;
        if (localGame.getIsGameover()) winner = Result.Winner.PLAYER_2;
        else if (remoteState.gameOver()) winner = Result.Winner.PLAYER_1;
        else if (timeMode && remainingSeconds() == 0) {
            winner = localGame.getScore() == remoteState.score() ? Result.Winner.DRAW
                : localGame.getScore() > remoteState.score() ? Result.Winner.PLAYER_1 : Result.Winner.PLAYER_2;
        } else return;
        // Infra는 결과 문자열을 그대로 양측에 전달한다. 서버가 기존 대전 규칙으로 한 번 확정한다.
        bridge.network().finishMatch("UI1|" + winner.name() + "|" + localGame.getScore() + "|" + remoteState.score());
    }

    @Override public void onMatchFinished(String result) {
        dispatch(() -> {
            if (phase != Phase.PLAYING) return;
            if (ABORTED.equals(result)) {
                showNetworkError("통신 오류로 경기가 중단되었습니다.");
                return;
            }
            String[] fields = result.split("\\|", -1);
            try {
                if (fields.length != 4 || !"UI1".equals(fields[0])) throw new IllegalArgumentException();
                Result.Winner winner = Result.Winner.valueOf(fields[1]);
                int score1 = Integer.parseInt(fields[2]);
                int score2 = Integer.parseInt(fields[3]);
                if (score1 < 0 || score2 < 0) throw new IllegalArgumentException();
                onMatchFinished(winner, score1, score2);
            } catch (IllegalArgumentException ex) {
                showNetworkError("경기 결과 형식을 확인할 수 없습니다.");
            }
        });
    }
    public void onMatchFinished(Result.Winner winner, int score1, int score2) {
        dispatch(() -> {
            if (phase != Phase.PLAYING || gameUi == null) return;
            phase = Phase.RESULT;
            gameUi.showP2PResult(winner, score1, score2, this::requestRematch, this::returnToMain);
        });
    }
    private void requestRematch() {
        if (!isPeerConnected()) { returnToMain(); return; }
        dispatch(this::showLobby);
    }
    public void onDisconnected(String reason) {
        dispatch(() -> {
            if (phase == Phase.CONNECTING) { onConnectionFailed(reason); return; }
            if (phase == Phase.JOIN) return;
            connected = false; showNetworkError(reason);
        });
    }
    @Override public void onError(String message, Throwable cause) {
        dispatch(() -> {
            if (phase == Phase.CONNECTING) onConnectionFailed(message);
            else if (phase != Phase.JOIN) showNetworkError(message);
        });
    }
    public void onNetworkError(String reason) { dispatch(() -> showNetworkError(reason)); }
    private void showNetworkError(String reason) throws IOException {
        if (phase == Phase.ERROR) return;
        loading.stop(); phase = Phase.ERROR;
        if (bridge.network().getLobbyState().phase() == LobbyPhase.PLAYING)
            bridge.network().finishMatch(ABORTED);
        Pane parent = menuRoot;
        if (gameUi != null && gameUi.designRoot.getScene() == stage.getScene()) {
            gameUi.suspendForNetworkIssue(); parent = gameUi.designRoot;
        }
        P2PError popup = new P2PError(reason, this::isPeerConnected,
            () -> dispatch(this::showLobby), this::returnToMain);
        showPopup(parent, popup.getRoot()); error = popup;
    }
    private boolean isPeerConnected() {
        connected = bridge.network().isConnected();
        return connected;
    }

    private void showPopup(Pane parent, Parent content) {
        removePopup();
        StackPane layer = new StackPane(content);
        layer.setId("gameSetupPopup");
        layer.setPrefSize(parent.getPrefWidth(), parent.getPrefHeight());
        layer.resize(parent.getPrefWidth(), parent.getPrefHeight()); layer.setPickOnBounds(true);
        overlay = layer; parent.getChildren().add(layer);
    }
    private void removePopup() {
        if (error != null) { error.close(); error = null; }
        if (overlay != null && overlay.getParent() instanceof Pane parent) parent.getChildren().remove(overlay);
        overlay = null;
    }
    private void stopGameView() {
        if (gameUi != null) { gameUi.stopP2PView(); gameUi = null; }
    }
    private void returnToMain() {
        close(); stage.setScene(menuScene); stage.sizeToScene();
    }
    private void dispatch(UiAction action) {
        Runnable task = () -> {
            if (phase == Phase.CLOSED) return;
            try { action.run(); }
            catch (Exception ex) { throw new IllegalStateException("P2P 화면 처리 실패", ex); }
        };
        if (Platform.isFxApplicationThread()) task.run(); else Platform.runLater(task);
    }
    private static Cell[][] copy(Cell[][] cells) {
        Cell[][] result = new Cell[cells.length][];
        for (int row = 0; row < cells.length; row++) result[row] = cells[row].clone();
        return result;
    }
    @FunctionalInterface private interface UiAction { void run() throws Exception; }
    @Override public void close() {
        if (phase == Phase.CLOSED) return;
        phase = Phase.CLOSED; connected = false; loading.stop(); statusClock.stop(); stopGameView(); removePopup();
        stage.removeEventHandler(WindowEvent.WINDOW_HIDDEN, onHidden);
        bridge.close();
    }
}
