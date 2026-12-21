package iti.iwish.client.features.gifts;

import iti.iwish.client.common.http.ApiException;
import java.nio.file.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.*;
import javafx.scene.media.*;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.beans.binding.Bindings;

import javafx.util.Duration;

public class GiftsController implements AutoCloseable {
    private final GiftsApi api;
    private final String giftId;
    private final Runnable back;
    @FXML private Label wishName;
    @FXML private Label contributors;
    @FXML private Label completed;
    @FXML private VBox videoPane;
    @FXML private VBox giftDetails;
    @FXML private VBox celebrationPane;
    @FXML private StackPane celebrationStage;
    @FXML private Canvas celebrationCanvas;
    @FXML private Button skipAnimationButton;
    @FXML private Label revealTitle;
    @FXML private Label status;
    @FXML private Button refreshButton;
    @FXML private Button playButton;
    @FXML private Button stopButton;
    @FXML private MediaView mediaView;
    private Gift gift;
    private MediaPlayer player;
    private Path localVideo;
    private GiftCelebration celebration;
    private boolean celebrationPlayed;
    private boolean closed;
    private long request;

    public GiftsController(GiftsApi api,String giftId,Runnable back){this.api=api;this.giftId=giftId;this.back=back;}
    @FXML private void initialize(){
        celebrationCanvas.widthProperty().bind(celebrationStage.widthProperty());
        celebrationCanvas.heightProperty().bind(celebrationStage.heightProperty());
        mediaView.fitWidthProperty().bind(Bindings.min(560, Bindings.max(0, videoPane.widthProperty().subtract(48))));
        celebration=new GiftCelebration(celebrationCanvas);
        Platform.runLater(this::refresh);
    }
    @FXML private void goBack(){if(!closed)back.run();}
    @FXML private void refresh() {
        if(closed)return;long revision=api.revision(),operation=++request;
        celebration.close();
        skipAnimationButton.setVisible(false);
        skipAnimationButton.setManaged(false);
        celebrationPane.setVisible(false);
        celebrationPane.setManaged(false);
        disposeVideo();
        gift=null;
        giftDetails.setVisible(false);
        giftDetails.setManaged(false);
        videoPane.setVisible(false);
        videoPane.setManaged(false);
        busy(true);
        status.setText("Loading your gift…");
        try{api.find(giftId).whenComplete((value,error)->Platform.runLater(()->{
            if(stale(revision,operation))return;
            if(error!=null){busy(false);status.setText(message(error));return;}
            render(value);status.setText("");
        }));}catch(RuntimeException error){busy(false);status.setText(message(error));}
    }
    private void render(Gift value) {
        gift=value;
        wishName.setText(value.wishName()==null?"Wish #"+value.wishItemId():value.wishName());
        contributors.setText("From "+value.contributors().stream().map(p->p.displayName()==null?p.username():p.displayName()).reduce((a,b)->a+", "+b).orElse("your contributing friends"));
        completed.setText("Completed "+value.completedAt());
        giftDetails.setVisible(true);
        giftDetails.setManaged(true);
        boolean recipient=api.isRecipient(value);
        revealTitle.setText(recipient?"Surprise! Your gift is ready":"Gift completed");
        celebrationPane.setVisible(recipient);
        celebrationPane.setManaged(recipient);
        videoPane.setVisible(recipient);
        videoPane.setManaged(recipient);
        busy(false);
        if(recipient&&!celebrationPlayed){
            celebrationPlayed=true;
            skipAnimationButton.setVisible(!Boolean.getBoolean("iwish.reduceMotion"));
            skipAnimationButton.setManaged(!Boolean.getBoolean("iwish.reduceMotion"));
            celebration.play(()->{
                skipAnimationButton.setVisible(false);
                skipAnimationButton.setManaged(false);
            });
        }
    }

    @FXML private void skipAnimation(){
        celebration.close();
        skipAnimationButton.setVisible(false);
        skipAnimationButton.setManaged(false);
    }

    @FXML private void playVideo() {
        if(closed||gift==null||!api.isRecipient(gift))return;
        if(player!=null) {
            if(player.getStatus()==MediaPlayer.Status.PLAYING){player.pause();playButton.setText("Resume greeting");}
            else{player.play();playButton.setText("Pause greeting");}
            return;
        }
        long revision=api.revision(),operation=++request;
        busy(true);
        status.setText("Preparing the greeting…");
        CompletableFuture.supplyAsync(GiftsController::copyGreeting).whenComplete((file,error)->Platform.runLater(()->{
            if(stale(revision,operation)) {
                if(file!=null)delete(file);
                return;
            }
            if(error!=null){playbackFailed();return;}
            localVideo=file;
            try {
                Media media=new Media(file.toUri().toString());
                MediaPlayer activePlayer=new MediaPlayer(media);
                player=activePlayer;
                mediaView.setMediaPlayer(activePlayer);
                Runnable onError=()->{
                    if(!stale(revision,operation)&&player==activePlayer)playbackFailed();
                };
                activePlayer.setOnError(onError);
                media.setOnError(onError);
                activePlayer.setOnReady(()->{
                    if(stale(revision,operation)||player!=activePlayer)return;
                    busy(false);
                    status.setText("");
                    playButton.setText("Pause greeting");
                    activePlayer.play();
                });
                activePlayer.setOnEndOfMedia(()->{
                    if(stale(revision,operation)||player!=activePlayer)return;
                    activePlayer.pause();
                    activePlayer.seek(Duration.ZERO);
                    playButton.setText("Play again");
                });
                if(activePlayer.getError()!=null||media.getError()!=null)onError.run();
            }catch(RuntimeException invalid){playbackFailed();}
        }));
    }

    private static Path copyGreeting() {
        Path file=null;
        try(var clip=GiftsController.class.getResourceAsStream("greeting.mp4")) {
            if(clip==null)throw new java.io.IOException("Bundled greeting is missing");
            file=Files.createTempFile("iwish-greeting-", ".mp4");
            Files.copy(clip,file,StandardCopyOption.REPLACE_EXISTING);
            return file;
        }catch(java.io.IOException failure) {
            if(file!=null)delete(file);
            throw new CompletionException(failure);
        }
    }
    private void playbackFailed() {
        if(closed)return;disposeVideo();busy(false);
        status.setText("This computer cannot play the greeting. Check its JavaFX media codecs, then try again.");
    }
    @FXML private void stopVideo(){disposeVideo();busy(false);status.setText("");}
    private void disposeVideo() {
        if(player!=null) {
            MediaPlayer previous=player;
            player=null;
            previous.setOnReady(null);
            previous.setOnError(null);
            previous.setOnEndOfMedia(null);
            previous.getMedia().setOnError(null);
            previous.stop();
            previous.dispose();
        }
        if(mediaView!=null)mediaView.setMediaPlayer(null);
        if(localVideo!=null){delete(localVideo);localVideo=null;}
        if(playButton!=null)playButton.setText("Play greeting");
        if(stopButton!=null)stopButton.setDisable(true);
    }
    private void busy(boolean loading) {
        refreshButton.setDisable(loading);
        playButton.setDisable(loading||gift==null||!api.isRecipient(gift));
        stopButton.setDisable(loading||player==null);
    }
    private boolean stale(long revision,long operation){return closed||api.revision()!=revision||operation!=request;}
    private String message(Throwable error) {
        while(error instanceof CompletionException&&error.getCause()!=null)error=error.getCause();
        return error instanceof ApiException?error.getMessage():"Cannot complete this gift request. Check the server connection and try Refresh.";
    }
    private static void delete(Path file) {
        try{Files.deleteIfExists(file);}
        catch(java.io.IOException ignored){file.toFile().deleteOnExit();}
    }
    @Override public void close(){
        closed=true;request++;
        if(celebration!=null)celebration.close();
        if(skipAnimationButton!=null){skipAnimationButton.setVisible(false);skipAnimationButton.setManaged(false);}
        disposeVideo();
    }
}
