package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;

/**
 * Full-stage Bink playback (credits/intro style): the video fills
 * the stage, and any key press, click, the end of the stream, or
 * Esc (stack pop) closes it through {@link Listener}. A stream
 * that fails to load closes immediately so callers can fall back.
 */
public final class VideoScreen extends UiScreen {
    public interface Listener {
        /** Playback ended or was skipped: pop this screen. */
        void onCloseRequest();
    }

    private final VideoWidget video;
    private Listener listener;
    private boolean open;

    public VideoScreen() {
        super("video", new Group());
        video = new VideoWidget();
        video.setOnFinished(() -> {
            if (open && listener != null) {
                listener.onCloseRequest();
            }
        });
        video.addListener(new InputListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                if (listener != null) {
                    listener.onCloseRequest();
                }
                return true;
            }

            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                if (keycode == Input.Keys.SPACE || keycode == Input.Keys.ENTER) {
                    if (listener != null) {
                        listener.onCloseRequest();
                    }
                    return true;
                }
                return false;
            }
        });
        ((Group) root()).addActor(video);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /**
     * Starts playback. Returns false (and stays closed) when the
     * stream cannot decode its first frame.
     */
    public boolean play(byte[] bikBytes) {
        video.setVideo(bikBytes, false);
        open = video.isPlaying();
        if (!open) {
            return false;
        }
        onEnter();
        return true;
    }

    /** Alias for {@link #play} call sites that treat it as a show. */
    public void show(byte[] bikBytes) {
        play(bikBytes);
    }

    /** Freezes or resumes playback on the current frame. */
    public void setPaused(boolean paused) {
        video.setPlaying(!paused);
    }

    @Override
    public void onExit() {
        open = false;
        video.dispose();
    }

    public void onResize(float stageWidth, float stageHeight) {
        video.setBounds(0, 0, stageWidth, stageHeight);
    }
}
