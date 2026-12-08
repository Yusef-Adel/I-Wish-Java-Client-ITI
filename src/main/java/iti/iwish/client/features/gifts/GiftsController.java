package iti.iwish.client.features.gifts;

import iti.iwish.client.common.http.ApiException;
import java.nio.file.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.media.*;
import javafx.stage.FileChooser;
import javafx.util.Duration;

public class GiftsController implements AutoCloseable {
    private final GiftsApi api;
    private final String giftId;
    private final Runnable back;
    @FXML private Label wishName;
    @FXML private Label contributors;
    @FXML private Label completed;
    @FXML private Label videoStatus;
    @FXML private Label status;
    @FXML private Button refreshButton;
    @FXML private Button uploadButton;
    @FXML private Button playButton;
    @FXML private Button stopButton;
    @FXML private MediaView mediaView;
    private Gift gift;
    private MediaPlayer player;
    private Path localDirectory;
    private boolean closed;
    private long request;

    public GiftsController(GiftsApi api,String giftId,Runnable back){this.api=api;this.giftId=giftId;this.back=back;}
    @FXML private void initialize(){Platform.runLater(this::refresh);}
    @FXML private void goBack(){if(!closed)back.run();}
    @FXML private void refresh() {
        if(closed)return;long revision=api.revision(),operation=++request;
        disposeVideo();busy(true);status.setText("Loading your gift…");
        try{api.find(giftId).whenComplete((value,error)->Platform.runLater(()->{
            if(stale(revision,operation))return;
            if(error!=null){busy(false);status.setText(message(error));return;}
            render(value);status.setText("");
        }));}catch(RuntimeException error){busy(false);status.setText(message(error));}
    }
    private void render(Gift value) {
        gift=value;
        mediaView.setVisible(value.video()!=null);mediaView.setManaged(value.video()!=null);
        wishName.setText(value.wishName()==null?"Wish #"+value.wishItemId():value.wishName());
        contributors.setText("From "+value.contributors().stream().map(p->p.displayName()==null?p.username():p.displayName()).reduce((a,b)->a+", "+b).orElse("your contributing friends"));
        completed.setText("Completed "+value.completedAt());
        videoStatus.setText(value.video()==null?"Your friends' greeting is on its way. Refresh this gift to check again.":"A message from your friends · "+value.video().durationSeconds()+" seconds");
        uploadButton.setVisible(value.canUploadVideo());uploadButton.setManaged(value.canUploadVideo());
        busy(false);
    }
    @FXML private void uploadVideo() {
        if(closed||gift==null||!gift.canUploadVideo())return;
        FileChooser chooser=new FileChooser();chooser.setTitle("Choose a greeting video");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("MP4 greeting (H.264/AAC)","*.mp4","*.MP4"));
        var selected=chooser.showOpenDialog(uploadButton.getScene().getWindow());
        if(selected==null)return;
        long revision=api.revision(),operation=++request;busy(true);status.setText("Uploading your greeting…");
        try{api.upload(giftId,selected.toPath()).whenComplete((value,error)->Platform.runLater(()->{
            if(stale(revision,operation))return;
            busy(false);
            if(error!=null){status.setText(message(error));return;}
            render(value);status.setText("Your greeting is ready for the gift recipient.");
        }));}catch(RuntimeException error){busy(false);status.setText(message(error));}
    }
    @FXML private void playVideo() {
        if(closed||gift==null||gift.video()==null)return;
        if(player!=null) {
            if(player.getStatus()==MediaPlayer.Status.PLAYING){player.pause();playButton.setText("Resume greeting");}
            else{player.play();playButton.setText("Pause greeting");}
            return;
        }
        Gift.Video video=gift.video();
        long revision=api.revision(),operation=++request;busy(true);status.setText("Downloading the private greeting…");
        CompletableFuture.supplyAsync(()->{
            try{return Files.createTempDirectory("iwish-greeting-");}
            catch(java.io.IOException failure){throw new CompletionException(failure);}
        }).whenComplete((directory,tempError)->{
            if(tempError!=null){Platform.runLater(()->{if(!stale(revision,operation)){busy(false);status.setText(message(tempError));}});return;}
            try{api.download(video,directory.resolve("greeting.mp4")).whenComplete((file,error)->Platform.runLater(()->{
                if(stale(revision,operation)){delete(directory);return;}
                if(error!=null){delete(directory);busy(false);status.setText(message(error));return;}
                localDirectory=directory;
                try {
                    Media media=new Media(file.toUri().toString());
                    player=new MediaPlayer(media);mediaView.setMediaPlayer(player);
                    player.setOnError(()->playbackFailed());media.setOnError(()->playbackFailed());
                    player.setOnReady(()->{
                        if(stale(revision,operation)){disposeVideo();return;}
                        busy(false);stopButton.setDisable(false);status.setText("");playButton.setText("Pause greeting");player.play();
                    });
                    player.setOnEndOfMedia(()->{if(player!=null){player.pause();player.seek(Duration.ZERO);playButton.setText("Play again");}});
                }catch(RuntimeException invalid){playbackFailed();}
            }));}catch(RuntimeException failure){delete(directory);Platform.runLater(()->{if(!stale(revision,operation)){busy(false);status.setText(message(failure));}});}
        });
    }
    private void playbackFailed() {
        if(closed)return;disposeVideo();busy(false);
        status.setText("This computer cannot play the greeting. Check its JavaFX media codecs, then try again.");
    }
    @FXML private void stopVideo(){disposeVideo();busy(false);status.setText("");}
    private void disposeVideo() {
        if(player!=null){player.setOnReady(null);player.setOnError(null);player.stop();player.dispose();player=null;}
        if(mediaView!=null)mediaView.setMediaPlayer(null);
        if(localDirectory!=null){delete(localDirectory);localDirectory=null;}
        if(playButton!=null)playButton.setText("Play greeting");
        if(stopButton!=null)stopButton.setDisable(true);
    }
    private void busy(boolean loading) {
        refreshButton.setDisable(loading);uploadButton.setDisable(loading||gift==null||!gift.canUploadVideo());
        playButton.setDisable(loading||gift==null||gift.video()==null);stopButton.setDisable(player==null);
    }
    private boolean stale(long revision,long operation){return closed||api.revision()!=revision||operation!=request;}
    private String message(Throwable error) {
        while(error instanceof CompletionException&&error.getCause()!=null)error=error.getCause();
        return error instanceof ApiException?error.getMessage():"Cannot complete this gift request. Check the server connection and try Refresh.";
    }
    private static void delete(Path directory) {
        try{Files.deleteIfExists(directory.resolve("greeting.mp4"));Files.deleteIfExists(directory);}
        catch(java.io.IOException ignored){directory.toFile().deleteOnExit();directory.resolve("greeting.mp4").toFile().deleteOnExit();}
    }
    @Override public void close(){closed=true;request++;disposeVideo();}
}
