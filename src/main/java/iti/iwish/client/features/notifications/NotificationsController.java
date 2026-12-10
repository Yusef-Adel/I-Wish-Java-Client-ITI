package iti.iwish.client.features.notifications;

import iti.iwish.client.common.http.ApiException;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.*;

public class NotificationsController implements AutoCloseable {
    private final NotificationsApi api;
    private final Consumer<String> openGift;
    @FXML private VBox notifications;
    @FXML private Button refreshButton;
    @FXML private Button moreButton;
    @FXML private Label status;
    private String after;
    private boolean closed;
    public NotificationsController(NotificationsApi api,Consumer<String> openGift){this.api=api;this.openGift=openGift;}
    @FXML private void initialize(){Platform.runLater(this::refresh);}
    @FXML private void refresh(){
        after=null;
        notifications.getChildren().clear();
        moreButton.setVisible(false);
        moreButton.setManaged(false);
        load();
    }
    @FXML private void loadMore(){load();}
    private void load() {
        if(closed)return;
        long revision=api.revision();refreshButton.setDisable(true);moreButton.setDisable(true);status.setText("Loading your notifications…");
        try {
            api.list(after).whenComplete((page,error)->Platform.runLater(()->{
                if(closed||api.revision()!=revision)return;
                refreshButton.setDisable(false);
                if(error!=null){moreButton.setDisable(after==null);status.setText(message(error));return;}
                for(Notification item:page.items())notifications.getChildren().add(row(item));
                after=page.nextAfterId();moreButton.setVisible(after!=null);moreButton.setManaged(after!=null);moreButton.setDisable(false);
                status.setText(notifications.getChildren().isEmpty()?"No gift notifications yet. Completed gifts will appear here.":"You're up to date. Refresh to check for new gifts.");
            }));
        }catch(RuntimeException error){refreshButton.setDisable(false);moreButton.setDisable(after==null);status.setText(message(error));}
    }
    private VBox row(Notification item) {
        Label title=new Label("GIFT_RECEIVED".equals(item.kind())?"Surprise! Your gift is ready":"A gift you helped fund is ready");
        title.getStyleClass().add("card-title");title.setWrapText(true);
        Label detail=new Label("Wish #"+item.wishItemId()+" · "+item.createdAt());detail.getStyleClass().add("muted");detail.setWrapText(true);
        Label state=new Label(item.readAt()==null?"New":"Read");state.getStyleClass().add("badge");
        Button view=new Button("Open gift");view.getStyleClass().add("primary");
        view.setOnAction(e->{
            if(closed)return;long revision=api.revision();view.setDisable(true);
            try{api.markRead(item.id()).whenComplete((ignored,error)->Platform.runLater(()->{
                if(closed||api.revision()!=revision)return;view.setDisable(false);
                if(error!=null)status.setText(message(error));else openGift.accept(item.giftId());
            }));}catch(RuntimeException error){view.setDisable(false);status.setText(message(error));}
        });
        HBox actions=new HBox(12,state,view);actions.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        VBox row=new VBox(12,title,detail,actions);row.getStyleClass().add("surface");return row;
    }
    private String message(Throwable error) {
        while(error instanceof CompletionException&&error.getCause()!=null)error=error.getCause();
        return error instanceof ApiException?error.getMessage():"Cannot load notifications. Check the server connection and try Refresh.";
    }
    @Override public void close(){closed=true;}
}
