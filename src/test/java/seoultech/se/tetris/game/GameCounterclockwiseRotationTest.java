package seoultech.se.tetris.game;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;
import static seoultech.se.tetris.game.CoreTestSupport.*;

class GameCounterclockwiseRotationTest {

    @ParameterizedTest
    @ValueSource(chars = {'I', 'J', 'L', 'O', 'S', 'T', 'Z'})
    void rotatesGeometryAndDirectionThroughAllFourStates(char type) {
        Game game = active(new Mino(type), 6, 3);
        Mino piece = current(game);
        String initial = contents(shapeOf(piece));
        for (int turn = 1; turn <= 4; turn++) {
            Cell[][] before = shapeOf(piece);
            game.rotateCCW();
            for (int r = 0; r < before.length; r++) {
                for (int c = 0; c < before.length; c++) {
                    assertSame(before[r][c], piece.getCell(before.length - 1 - c, r));
                }
            }
            assertEquals(Math.floorMod(-turn, 4), piece.getRotationState());
            assertEquals(6, piece.getRow());
            assertEquals(3, piece.getCol());
        }
        assertEquals(initial, contents(shapeOf(piece)));
    }

    @ParameterizedTest
    @CsvSource({"T,17,4", "I,16,2"})
    void usesTheCounterclockwiseKickAtTheFloor(char type, int row, int col) {
        Game game = active(new Mino(type), 18, 3);
        game.rotateCCW();
        assertEquals(3, current(game).getRotationState());
        assertEquals(row, current(game).getRow());
        assertEquals(col, current(game).getCol());
    }

    @ParameterizedTest
    @CsvSource({"-2,0", "7,6"})
    void verticalIUsesTheCounterclockwiseKickAtEitherWall(int start, int expected) {
        Game game = active(new Mino('I'), 5, 3);
        game.rotateCW();
        at(current(game), 5, start);
        game.rotateCCW();
        assertEquals(0, current(game).getRotationState());
        assertEquals(expected, current(game).getCol());
    }

    @ParameterizedTest
    @ValueSource(chars = {Mino.LINE_CLEAR, Mino.COLUMN_CLEAR})
    void attachedCellReturnsAfterOppositeRotations(char item) {
        Game game = active(new Mino('T', item), 6, 3);
        String original = contents(shapeOf(current(game)));
        game.rotateCCW();
        game.rotateCW();
        assertEquals(original, contents(shapeOf(current(game))));
        assertEquals(0, current(game).getRotationState());
    }

    @Test
    void blockedRotationKeepsPositionShapeAndDirection() {
        Game game = active(new Mino('T'), 6, 3);
        Mino piece = current(game);
        String original = contents(shapeOf(piece));
        // 현재 T가 차지한 네 칸 이외의 공간을 모두 막는다.
        for (int r = 0; r < Game.ROWS; r++) {
            fillRow(board(game), r);
        }
        for (int r = 0; r < piece.getHeight(); r++) {
            for (int c = 0; c < piece.getWidth(); c++) {
                if (!piece.getCell(r, c).isEmpty()) {
                    board(game).setCell(6 + r, 3 + c, new Cell());
                }
            }
        }
        game.rotateCCW();
        assertEquals(original, contents(shapeOf(piece)));
        assertEquals(0, piece.getRotationState());
        assertEquals(6, piece.getRow());
        assertEquals(3, piece.getCol());
    }

    @Test
    void weightDoesNotRotate() {
        Game game = active(new Mino('I', Mino.WEIGHT), 6, 3);
        String before = contents(shapeOf(current(game)));
        game.rotateCCW();
        assertEquals(before, contents(shapeOf(current(game))));
        assertEquals(0, current(game).getRotationState());
    }

    @ParameterizedTest
    @ValueSource(strings = {"paused", "gameover", "deleting", "no current"})
    void inactiveGameRejectsCounterclockwiseRotation(String state) {
        Game game = active(new Mino('T'), 5, 3);
        switch (state) {
            case "paused" -> game.pause();
            case "gameover" -> game.gameover();
            case "deleting" -> set(game, "isWaitingDelete", true);
            case "no current" -> set(game, "currentMino", null);
        }
        Mino before = current(game);
        game.rotateCCW();
        assertSame(before, current(game));
        if (before != null) assertEquals(0, before.getRotationState());
    }
}
