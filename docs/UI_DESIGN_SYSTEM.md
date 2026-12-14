# i-Wish JavaFX UI baseline

Use this guide and common/styles/app.css for every feature screen. Visual source: [i-Wish Design System in Stitch](https://stitch.google.com/projects/8208628256409612207), inspected 7 December 2026. The extracted reference and feature-screen index live in [design/STITCH_REFERENCE.md](design/STITCH_REFERENCE.md). This is a native JavaFX adaptation, not an HTML export or a claim that all domain screens exist.

## Start with the actual preview

From this client repository root, with JDK 21+ and a display:

```bash
./mvnw -Djavafx.mainClass=iti.iwish.client.common.styles.StylePreviewLauncher javafx:run
```

Windows: mvnw.cmd. This opens a local component gallery without a server: actions and their states, editable labeled fields, invalid input, a confirmation dialog, card/badges, funding progress, message bubbles and a navigation specimen. Gallery controls are specimens, not working domain features. In the F01/F09 feature branch, ./mvnw javafx:run opens accounts; -Diwish.connectionOnly=true retains HTTP diagnostics. [Preview image](design/javafx-components.png) records the shipped baseline; launch it for real sizing/focus/dialog behavior.

## Source authority

HTTP_API.md and schema.sql in the server repository define behavior and data. Stitch supplies visual structure and identity. This guide records the JavaFX mapping and explicit adaptations when the mockup shows unsupported behavior. Never add database fields or new APIs merely because a generated screen includes them. Small implementation choices (minimum control height, error text, keyboard focus) support desktop usability and are not quoted instructor requirements.

## Colors

The named values in app.css are JavaFX looked-up colors. Use those names in feature CSS instead of a second palette. JavaFX does not support browser var(--token), rem, media queries, flexbox, or web CSS imports.

| JavaFX color | Value | Role |
| --- | --- | --- |
| -iwish-canvas | #FFF8F2 | Warm off-white page |
| -iwish-surface | #FFFFFF | White card/input |
| -iwish-ink | #2B1B3D | Deep plum body/headings; text on coral/mint/yellow |
| -iwish-muted | #513F64 | Supporting text |
| -iwish-coral | #FF6B4A | Primary action and selected navigation |
| -iwish-violet | #7B4DFF | Secondary action, links and focus |
| -iwish-yellow | #FFC93C | Celebration/attention accent |
| -iwish-mint | #2FD6A3 | Completed/success badge |
| -iwish-error | #BA1A1A | Error text/destructive action |
| -iwish-outline | #EADFD5 | Subtle surface border from selected screen references |
| -iwish-lilac | #E7DEFF | Message/badge tint |
| -iwish-peach | #FFDAD2 | Funding track |
| -iwish-progress | #D62E63 | Funding fill with sufficient contrast on the peach track |

Use plum text on coral/mint/yellow, white text on violet/error. Do not switch primary pills to white-on-coral: the inspected design system specifies plum for contrast. Success message text uses darker #126A52 on the light background; mint alone is a background/accent. Do not communicate state by color alone. Error labels explain the problem; funded badges also say what happened.

## Bundled typography

Stitch specifies Nunito headings, Commissioner body/labels and Source Code Pro amounts. Licensed static instances are bundled under common/fonts and renamed **IWish Display**, **IWish Body**, **IWish Amount** to distinguish generated static derivatives and respect reserved font names. No OS installation or network request is required. OFL notices and exact source/blob/file hashes are committed in that directory. [Nunito source](https://github.com/google/fonts/tree/main/ofl/nunito), [Commissioner source](https://github.com/google/fonts/tree/main/ofl/commissioner), [Source Code Pro source](https://github.com/google/fonts/tree/main/ofl/sourcecodepro).

| Class | JavaFX type |
| --- | --- |
| display | IWish Display 40, extra bold |
| title | IWish Display 28, bold |
| section-title | IWish Display 22, bold |
| card-title | IWish Display 18, bold |
| default / body-large | IWish Body 14 / 16 |
| field-label | IWish Body 14, semibold |
| amount | IWish Amount 14, semibold; money only |
| muted | Supporting plum text; inherits size |

JavaFX line metrics are not browser line-height/letter-spacing; size and layout use native controls. Set wrapText on long labels and let layouts measure actual text. Do not shrink important body copy to fit a fixed card.

## Apply once, reuse everywhere

```java
Scene scene = new Scene(loader.load(), 1280, 800);
AppTheme.apply(scene);                 // on JavaFX thread, before show
// For a native Dialog:
AppTheme.apply(dialog.getDialogPane());
```

AppTheme loads bundled fonts and attaches app.css idempotently. Apply to every independently created Scene/DialogPane. The application owns shared dependencies and supplies feature controllers through FXMLLoader's controller factory; styles do not replace that pattern. Reuse common/navigation/AppShellController and the ClientApplication composition pattern for one signed-in sidebar. The gallery's sidebar is a style specimen, not the app's navigation service.

```xml
<VBox styleClass="page" spacing="24">
    <Label text="My wishlist" styleClass="title" />
    <Button text="Add wish" styleClass="primary" />
    <TextField promptText="Add a note" />
</VBox>
```

Load FXML from your feature resources and keep feature CSS beside it. Global app.css owns shared appearance; feature CSS owns local layout only. Do not inline copy the palette into every FXML or put SQL in controllers. Use Label.labelFor for fields, a readable name/help for icon controls and accessibleText for progress.

## Component vocabulary

| Style/class | Use |
| --- | --- |
| page | 28px page padding; default 24px section spacing |
| Button + primary | Main coral action; short verb, usually one main action per task |
| Button + secondary | Violet alternative action |
| Button, no variant | Neutral/ghost action, e.g. Cancel |
| Button + danger | Explicit destructive action; confirm when appropriate |
| TextField/PasswordField/TextArea | Native field styling; 16px radius, violet focus |
| invalid + error-text | Invalid field border and separate explanatory Label |
| surface / wish-card | White surface; 24px / varied 18-28px radii |
| badge + success / attention | Textual completion or attention badge |
| ProgressBar | Monetary progress; magenta fill, peach track |
| sidebar + sidebar-content | White gift-box shell and padding |
| gift-lid + gift-knot | Violet top band and gold center rectangle; use StackPane/Rectangle composition |
| ToggleButton + nav-item | Coral selected state, keyboard focus |
| message-received / message-sent | White outlined / lilac chat bubbles |
| AppTheme.apply(DialogPane) | Native styled dialog; owner, keyboard focus and result remain native |

Use spacing 4, 8, 16, 24, 28, 32, 40px. Favor VBox/HBox/BorderPane/GridPane/FlowPane/TilePane and grow constraints, not fixed x/y coordinates. Product references target 1280×800, sidebar about 240px; plan smaller windows with wrapped content and ScrollPane. JavaFX has no automatic responsive breakpoints: feature owners implement and inspect their layout. The component preview supports 900×640 and above; the connection starter retains its original 560×320 minimum. Those are different surfaces, not a universal product minimum.

## Required states

Loading: disable duplicate submission, keep input, show progress/message, do network work off the JavaFX thread. Success/error callbacks use Platform.runLater; ignore callbacks after closing the feature. Empty: explain what is missing and offer the relevant next action. Error/offline: retain the form and provide a useful retry. Invalid: show field-specific text. Disabled: explain when an unavailable action matters. Keyboard: keep tab order, visible focus, Enter/default and Escape/cancel appropriate to the task. Use a confirmation Dialog for consequential removal, not every small action.

Funded progress must derive from BigDecimal funded/target amounts; convert only the final presentation ratio to double for ProgressBar. Show amount/target/remaining in EGP as well as the visual indicator. Segmented dots, if added later, represent monetary percentage, never an invented number of required friends. No contribution logic is implemented by the gallery's fictional 750/1200 example.

Motion is optional; the baseline ships static native states. Keep any future celebration brief/non-looping and provide a way to avoid it. Do not add browser prefers-reduced-motion CSS to JavaFX or an animation framework just for hover states.

## Mockup adaptations that every agent must read

| Stitch concept | Current implementation instruction |
| --- | --- |
| Email-only login | F01 contract logs in by username; registration includes username/email/displayName/password. Add username input and map form data explicitly. Confirm password is client validation, never persisted. |
| Search by name/email, exposed email rows | Current user search is exact username; public user summaries omit email. Use username labels and avoid inventing directory/email disclosure APIs. |
| First/last name | API has displayName; combine locally if retaining both visual fields, or show one display-name input. |
| Birthday, phone, profile editing, priority gifts | Unspecified schema/API extras. Omit for current scope unless separately agreed with migrations/contracts. |
| Forgot password, say thank you, mark all read | No current contract route. Omit unsupported controls or agree a feature before exposing a promise. |
| Dollars and “3 of 5 chipped in” | EGP amounts and funded/target money. Count of contributors can be supplementary factual text, not the funding rule. |
| “Maya's gifts” friend-wide secret group | One conversation per wishItemId; label the specific wish. Owner excluded from every operation/history. |
| Mock notification types | Contract currently defines completion recipient/contributor notices; do not invent a notification feed for every mock event. |
| Editable target price | Server snapshots catalog price at addition; client cannot change it. |
| Contributor names before completion | Do not expose identities in recipient wishlist responses; use authorized gift reveal after completion. |

## Artwork and scope

The inspected project contains line-art gift logos, gift-card/band motifs, small gold details and selected-screen refinements that remove extra bows. Do not recreate a new logo with emoji, fetch random product imagery, or add a bow to every card. The baseline deliberately uses the verified violet lid and gold center geometry; specialized splash/illustration/product/media assets must be exported from the selected reference or supplied/licensed when their owner implements that screen. No unsupported “assets exported from Stitch” claim is made here: its ZIP export did not return a downloadable artifact in this session. The committed JavaFX preview, typography and extracted tokens remain usable offline.

Before a UI PR: launch the actual feature, inspect target/smaller windows, run ./mvnw -Diwish.uiTest=true test where supported, and attach meaningful screenshots. The preview proves shared appearance, not the business behavior or the final completeness of any domain screen.
