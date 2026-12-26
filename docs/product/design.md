# Visual design

How Butaca looks and why. Read it before adding a page or a component.

## Direction: "Ticket"

The maintainer chose it on 2026-12-24 between two directions, with two changes: another page background, and the seat shape of the other direction.

A purchase looks like a printed ticket, because the buyer is in a hurry, on a phone, with a clock running. Each decision answers one of their questions:

| Question             | Answer in the design                                     |
| -------------------- | -------------------------------------------------------- |
| Which place is mine? | The row and the seat are the largest figures on the page |
| What does it cost?   | The price is always on the stub, behind the tear line    |
| Is it mine?          | It is yellow                                             |
| How long do I have?  | The time left and the total stay in view on a phone      |

The rejected direction, "House plan", started from the map of the house. It needed the shape of each venue, which the API does not have.

## Tokens

[`tokens.css`](../../frontend/src/styles/tokens.css) is the only place for raw colours and sizes. [`design-tokens.test.mjs`](../../frontend/tools/design-tokens.test.mjs) checks the contrast of the pairs below, and that every style of the application uses only tokens.

| Background        | Use                                                | Text allowed on it                       |
| ----------------- | -------------------------------------------------- | ---------------------------------------- |
| `--color-page`    | Behind the tickets. Changing it is one line        | `text`, `text-soft`, `danger`, `success` |
| `--color-paper`   | Tickets, controls, messages                        | `text`, `text-soft`, `danger`, `success` |
| `--color-mine`    | **Only what the buyer holds or owns**              | `text`, `text-soft`, `danger`            |
| `--color-action`  | Main button                                        | `on-action`                              |
| `--color-success` | Only the answer that lets a person in, at the door | `on-action`                              |

- **Yellow means "this is yours" and nothing else.** Never use it to decorate, to highlight or for a warning.
- `--font-display` is for titles, places, prices and the clock. `--font-text` is for everything else. Both are Sofia Sans, served by us under the [Open Font License](../../frontend/src/styles/fonts).
- Figures that change in place, such as the clock, use `font-variant-numeric: tabular-nums`.
- Space and type use `rem`, so they follow the text size of the browser. Controls use `--size-target`, which is over 44 px.
- `--size-page` is the widest a page gets. In a list, a ticket sets `--size-stub` to `--size-stub-list`, because its stub only has a price.
- The layout changes once, at `48rem`. A media query cannot read a token, so write it as it is.
- Corners are square. Only the holes of a ticket and the seats are round.
- Motion uses `--duration-short`, which is zero when the system asks for reduced motion.

## Components

They are in [`shared`](../../frontend/src/app/shared).

| Component                         | Use it for                                                  | Keep in mind                                                                                                                                                                                                                                        |
| --------------------------------- | ----------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `butacaButton`                    | An action on `<button>`, or a step on `<a>`                 | One primary button per ticket; the others are `quiet`. Always bind `[sending]` on a button that sends something: it stops the second click. While it is sending, change the text too: "Paying €128.00"                                              |
| `butaca-field` with `butacaInput` | One text control of a Signal Form                           | Give every validation rule a `message`. The error appears when the buyer leaves the control                                                                                                                                                         |
| `butaca-message`                  | The result of an action, or something to know before acting | An error interrupts the screen reader, a success waits and a note is not announced. When a success appears after an action, put the `@if` inside a `<div aria-live="polite">` that is always on the page. Errors of one control belong to its field |
| `butaca-dialog`                   | A question that must be answered first                      | Name the seats in the heading and the consequence in the text: both are read when it opens. Put the safe answer first, because it gets the focus                                                                                                    |
| `butaca-ticket-card`              | A show, a section, a hold or a ticket                       | Its state is `available`, `mine` or `sold-out`. What you get goes in the body and what you pay in the `stub`. Between tickets of a list, use `--tear`                                                                                               |
| `butaca-seat`                     | The row and number of **one numbered seat**                 | Never in a general admission section, and never as an icon                                                                                                                                                                                          |

The number sits inside the seat, seen from above, so the shape carries the information.

## Words

- Say the lowest price as "From €24.00", also before sales open.
- For general admission, say "Standing, no assigned place". Do not leave the row and the seat empty.
- Say what happens next: "They go back on sale at once", not "Are you sure?".
- Use the terms of the [glossary](glossary.md).

## Avoid

- Shadows, gradients, pills, and cards that are all the same.
- Colour as the only signal. A sold-out show has its stub torn off **and** says "Sold out".
- Small capital labels above titles, stock pictures, emojis as icons and advertising phrases.
- Anything that does not help to understand the place, the price or the time.
