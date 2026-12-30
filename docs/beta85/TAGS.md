# Tags on every cover (after beta 84, not in it)

Owner, Dec 29 2026: 20:49 "How come this dont get tags" (books he is in the middle of, and ones he hasn't started) ->
20:52 "Do b but improve it" (B = add both "Reading" and "Not started"). The improved picture was sent to him in the chat
(`tags-improved.png`; not here, it shows his own Library). **He said yes to building it on Dec 29 at 20:56: the improved look, bottom left.** That is a yes to build, not to release: beta 85 needs its own clear yes. Colors: `tag-colors.webp`.

## The look
- **Quiet glass** for the everyday ones: "Reading" (two pages), "Not started" (a circle). Smaller (word 9 dp instead of 10.5, about 15 dp high), the cover blurred behind it, tint 0x0E0E11 at about 52%, thin white rim at about 25%, white word.
- **Color with a dark word** (0x141416) for what he should notice: new FFB37A, Caught up 8FC7F5, Finished 7FD8A0, On a break FFD27A, Dropped FF8A8E. Same place, a little bigger. Never a red filled in the app's own accent.
- **Bottom left corner of the cover** (owner, Dec 29 20:54: "Maybe put them on bottom corner?"; picture `tags-corner.png` sent in the chat): faces and titles stay free. Small covers of a list: inside the bottom edge like now.
- On Home and in sources the rating sits in that corner (`MugiShelfCover`): when a cover has a tag, the rating goes to the bottom right.

## Where in the code
- `MugiCoverMarks` in `MugiDropped.kt`: `decide` gets READING (something read, not all, nothing new) and NOT_STARTED (nothing read); order: Dropped, On a break, new, Finished, Caught up, Reading, Not started. `inLibrary` then shows all of them.
- In sources and on Home: a saved book that isn't started keeps saying "In Library" (that's what matters there); one you're reading says "Reading".
- Drawing: `Mark`, `MugiCoverMark`, `MugiCoverStrip` in `BrowseBadges.kt`. A live blur per cover is too heavy in a grid: draw the tint a little darker without blur, or blur once.
- The switch "Marks on covers" (Home > Edit Home) turns all of it off, like now. Tests: `MugiDroppedTest`.
