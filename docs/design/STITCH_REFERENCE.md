# Inspected Stitch reference

Source: https://stitch.google.com/projects/8208628256409612207 — project title **i-Wish Design System**. Inspected in the authenticated browser on 7 December 2026. This file records selected visible design evidence for agents without access. It does not grant access or replace the instructor scope, HTTP contract or live source.

## Design-system board

Verified palette: warm off-white #FFF8F2, coral #FF6B4A, violet #7B4DFF, yellow #FFC93C, mint #2FD6A3 and plum #2B1B3D. Supporting values include #513F64 muted ink, #D62E63 coral-magenta, #FFDAD2 peach and #E7DEFF lilac. Selected dialogs/cards also use beige #EADFD5 and gold #D4A94F artwork. Plum-on-coral and white-on-violet are specified in the board. AppTheme/app.css translate this light scheme only; dark mode is not implemented.

Verified fonts: Nunito display/headings (40/28/22/18px), Commissioner body/labels (16/14/12px), Source Code Pro monetary amounts (14px). Verified spacing: 4/8/16/24/28/32/40px. Components include primary/secondary pills, labeled fields with violet focus, white cards, progress, dialogs, gift-box notification surfaces, navigation and typography specimens. See UI_DESIGN_SYSTEM.md for native JavaFX classes and adaptations.

## Screen index and ownership

| Visible screen title | Feature owner / intended use |
| --- | --- |
| i-Wish — Design System | Everyone: common typography/colors/components |
| i-Wish — Splash Screen 1; Splash Screen 2; Welcome | Youssef F01/F14: reference only; preserve selected variant, do not confuse prompt history with current screen |
| i-Wish — Log in; Create an account | Youssef F01: centered card-free forms; adapt username/displayName fields |
| i-Wish — Home | Shared integration: one coordinated shell; not an extra assigned backend feature |
| i-Wish — Friends; Add Friend Dialog; Remove Friend Dialog | Rokaya F02/F03: stacked request rows, friend grid and confirmation |
| i-Wish — My Wishlist; Add Wish Dialog; Edit Wish Dialog | Rokaya F04 with Ramez F06 catalog integration |
| i-Wish — Friend's Wishlist | Rokaya F05 |
| i-Wish — Wish Details & Contribution | Ramez F07/F08: EGP and monetary progress |
| i-Wish — Notifications | Ramez F08 + Youssef F09; implement contracted completion notices |
| i-Wish — Gift Reveal | Youssef F09: recipient contributors/video |
| i-Wish — Messages | Soliman F10–F12: split conversation/history/composer layout; adapt group to item-secret |
| i-Wish — Your Profile | Optional visual concept; profile editing/birthday/phone APIs are not currently contracted |

## Selected visual refinements

Warm off-white pages use generous breathing room. Navigation is a white gift-box-style sidebar with violet top band, a small gold element, top-aligned navigation and profile area at bottom. Later Home refinements remove the middle orange ribbon and restore Recent activity to a plain card; do not blindly copy the original prompt's extra decoration. Dialogs use rounded white/beige surfaces, violet top band and small centered gold block; selected refinements remove bows from friend request/dialog surfaces. Wishlist cards have varied rounded corners and scrollable grids. Login/registration are centered without a large illustration. Messages use white received bubbles, lilac sent bubbles, plain background and a rounded composer, not wallpaper or green chat styling.

The source contains generated fictional names, counts, product images and UI-only concepts. They are not seed accounts or real application state. Read the adaptation table in UI_DESIGN_SYSTEM.md before coding. Do not implement birthdays/priority/phone/forgot-password, public email search, friend-wide secret chat or a fixed required contributor count without an explicit contract change.

## Offline reference

[Actual JavaFX baseline](javafx-components.png) and the runnable component preview show shipped shared styles, not screenshots exported from Stitch or completed domain screens. Bundled fonts include license/provenance. Specialized gift artwork and full individual screen exports are not bundled; obtain the chosen reference assets when implementing that screen instead of inventing replacements. The Stitch ZIP export did not yield a retrievable download in this session.
