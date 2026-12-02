package Duskis.gui;

import Duskis.engine.Action;
import Duskis.engine.BrickBreakerEngine;
import Duskis.engine.Controller;

import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;

/** Lets a human play: turns held arrow / A-D keys into {@link Action}s. */
public final class KeyboardController extends KeyAdapter implements Controller {
    private boolean leftHeld;
    private boolean rightHeld;

    @Override
    public Action decide(BrickBreakerEngine game) {
        if (leftHeld && !rightHeld) {
            return Action.LEFT;
        }
        if (rightHeld && !leftHeld) {
            return Action.RIGHT;
        }
        return Action.NONE;
    }

    @Override
    public void keyPressed(KeyEvent e) {
        switch (e.getKeyCode()) {
            case KeyEvent.VK_LEFT, KeyEvent.VK_A -> leftHeld = true;
            case KeyEvent.VK_RIGHT, KeyEvent.VK_D -> rightHeld = true;
            default -> {
            }
        }
    }

    @Override
    public void keyReleased(KeyEvent e) {
        switch (e.getKeyCode()) {
            case KeyEvent.VK_LEFT, KeyEvent.VK_A -> leftHeld = false;
            case KeyEvent.VK_RIGHT, KeyEvent.VK_D -> rightHeld = false;
            default -> {
            }
        }
    }
}
