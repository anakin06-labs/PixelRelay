# UXR chapter. Same form as 01_all.py.
CHAPTERS = [
('uxr-disko-game', 'Disko in a game', [('Disko in a game', 'disko'), ('Disko at rest and in an emulator', 'disko-rest'), ('when a card is made', 'when'), ('how a state reaches the player', 'reach'), ('frame, controller', 'controller')], [
 ('Where he is', [
  ('UX-DGAME-01', 'While a game is played in an emulator, Disko is at the edge of the screen and shows how the save of that game stands.', 'PR-DISKO-1.1', ''),
  ('UX-DGAME-51', 'It is the same whichever way the game was started: in the emulator itself or from any front end. He names the game before it has made a save.', 'PR-DISKO-1.7', ''),
  ('UX-DGAME-02', 'His looks at rest and his strip at the edge are the same as with no game open (UX-DEMU-01 to UX-DEMU-15).', 'PR-DISKO-1', ''),
  ('UX-DGAME-03', 'He never opens by himself. What he has to tell waits until he is pressed, and the badge on him says that there is something.', 'PR-DISKO-1.6', ''),
 ], [('img/disko-states.png', '', 'Disko\'s five states: beside the game, pushed to the edge, and pressed.')]),
 ('The bubble', [
  ('UX-DGAME-04', 'Pressed, Disko opens one bubble. The whole bubble is his speech. He stands beside it and is never drawn inside it.', 'PR-DISKO-1', ''),
  ('UX-DGAME-05', 'The bubble has one of two forms, status or action, and one size for both (UX-DEMU-18).', 'PR-DISKO-1', ''),
 ]),
 ('The status form', [
  ('UX-DGAME-06', 'The status form shows the game\'s cover, the game\'s name, one line that says how the save stands, and one mark.', 'PR-DISKO-1', ''),
  ('UX-DGAME-07', 'The line of a synced save is the state and the time, as in "Synced · 10:40 PM".', 'PR-SYNC-5, PR-DISKO-1', ''),
  ('UX-DGAME-08', 'While he is at work on the save the line is one of "Checking", "Save found", "Uploading" and "Downloading", and a moving bar stands at the foot in the place of "Sync". When the save is there, the line is "Synced" and "Sync" is back.', 'PR-DISKO-1.9', ''),
  ('UX-DGAME-09', '"Save found" is shown from the moment the game has written a save until that save leaves, with the turning mark. "Uploading" and "Downloading" have the arrow, up or down.', 'PR-DISKO-1.9', ''),
  ('UX-DGAME-10', 'At the foot of the bubble stands the button "Sync", as wide as the bubble.', 'PR-DISKO-1.3', ''),
  ('UX-DGAME-11', 'While it waits for the server, or the server cannot be reached, the line is "Not synced · Server not reached". After a sync that did not go through it is "Not synced · Sync failed". Nothing in the bubble is red then, since nothing is asked of the player.', 'PR-SYNC-4', ''),
  ('UX-DGAME-44', 'The mark of the status form is the tick when the save is synced, the arrow while it moves, a turning mark while it is checked and when a save was found, a crossed-out cloud while it is not synced, and the gray mark for a game with no save yet (UX-ALL-32). None of them is red.', 'PR-SCREEN-3', ''),
  ('UX-DGAME-45', '"Sync" can be pressed at any moment, also while the game runs: when the save is synced, while it is not synced, and for a game with no save yet. The press is answered at once: the line says "Checking", the mark turns and the bar moves. While the bar stands there he is at work already, and nothing has to be pressed.', 'PR-DISKO-1.3', ''),
 ], [('disko', '2', 'The game in hand, synced'), ('disko', '11', 'A save found'), ('disko', '3', 'A save moving'), ('disko', '7', 'While a look runs: "Checking"')]),
 ('The status form, not synced', [
  ('UX-DGAME-47', 'After a sync that did not go through, the status form is the same as when the server is not reached: the cover, the game\'s name, the crossed-out cloud, and "Sync" at the foot. Only the line differs: "Not synced · Sync failed". The app tries again by itself, and a tap on "Sync" looks at this game again at once.', 'PR-SYNC-4', ''),
 ], [('disko', '8', 'The server is not reached'), ('disko', '10', 'A sync that failed')]),
 ('The action form', [
  ('UX-DGAME-12', 'The action form has the status part on top: the cover, the game\'s name, the save\'s file name, what the matter is, and the mark.', 'PR-DISKO-1, PR-SCREEN-4', ''),
  ('UX-DGAME-13', 'Under it stands his one line that explains and asks, and under that the saves as tiles.', 'PR-SCREEN-4, PR-DISKO-1', ''),
  ('UX-DGAME-14', 'A newer save: "Newer save found", his line "Found a newer save. Restart to load it.", and one tile with the save\'s time, then "from" and its device, then its size (as in "Today, 11:02 AM", "from Nova · 8 KB") and the button "Restart". Only "Restart" is pressed, not the tile.', 'PR-DISKO-1.5', ''),
  ('UX-DGAME-15', '"Restart" closes the emulator and opens it again, so that the newer save is loaded. The emulator is never restarted unasked.', 'PR-DISKO-1.5', ''),
  ('UX-DGAME-16', 'Two saves: "Two different saves", his line "Saved on two devices. Pick one to keep.", and two tiles, each with the save\'s time, then "from" and its device, then its size (as in "Today, 11:10 AM", "from this device · 8 KB"). A tile has no button. A tap on a tile picks that save.', 'PR-SAFE-2.2', ''),
  ('UX-DGAME-17', 'Nothing is overwritten before the player picks. Both saves stay in the game\'s history.', 'PR-SAFE-2', ''),
  ('UX-DGAME-18', 'In the action form the choice is the only thing to press. The Sync button is not there.', 'PR-DISKO-1', ''),
  ('UX-DGAME-19', 'A save that is held back is asked about in the same bubble and with the same tiles as two different saves. In the place of "Two different saves" stands the line that names what looks wrong, one of six: "Blank save", "Smaller save", "Missing files", "Major change", "Different format", "Older save". His line is "Pick one to keep." The first tile is the save on this device. The second is the save last synced, with its time and "last synced" in the place of the device (as in "25 Dec, 9:30 PM", "last synced · 8 KB"). A tap on a tile picks that save.', 'PR-SAFE-3.1', ''),
  ('UX-DGAME-20', 'After a save is picked or "Restart" is tapped the bubble closes. The emulator closes and opens again only where a newer save has to be put in place: after "Restart", and after the pick of a save that is not the one on this device. A picked save of this device goes up, and the badge shows the arrow and then the tick.', '', ''),
  ('UX-DGAME-21', 'A newer save is called "Newer save found" on Disko, on the bottom card and on a game\'s page. One state is said the same way at every level (UX-ALL-33).', 'PR-SCREEN-2', ''),
  ('UX-DGAME-22', 'A tile names its save by its time first, then "from" and the device, then its size. The file name stands once, on the game\'s card at the top of the bubble, not on each tile (UX-DEMU-35, UX-ALL-44).', '', ''),
 ], [('disko', '4', 'A newer save found, with Restart'), ('disko', '5', 'Two different saves'), ('disko', '6', 'A save held back')]),
 ('A game that is missing on the server', [
  ('UX-DGAME-48', 'While a game that is missing on the server is played, the bubble is the usual card, at the usual size. In the place of the box art stands a gray disc or a gray cartridge, by the game\'s console, in a dashed frame. Beside it stand the game\'s name, the console\'s name under it, and the gray crossed-out cloud as the mark. In the place of "Sync" stands his line: "Not on your server. Saves won\'t sync." Nothing in it is pressed.', 'PR-DISKO-1.4', ''),
  ('UX-DGAME-49', 'At rest he carries the same gray mark, and at the edge his strip is broken into pieces, so that it is seen without a tap (UX-DEMU-70, UX-DEMU-71). He does not open by himself.', 'PR-DISKO-1.4, PR-DISKO-1.6', ''),
  ('UX-DGAME-50', 'Once the server has the game, the gray mark goes, the strip is whole again, and the bubble is the usual one (UX-DGAME-06).', 'PR-DISKO-1.4, PR-GAME-3.4', ''),
 ], [('disko', '12', 'Missing on the server: a disc game'), ('disko', '13', 'Missing on the server: a cartridge game')]),
 ('A game he cannot place', [
  ('UX-DGAME-52', 'A game runs, and nothing has told which one it is: the bubble is the card of a game with the name "Unknown game", the gray cartridge in a dashed frame and the gray crossed-out cloud. In the place of "Sync" stands his line: "I can\'t tell which game this is." Nothing in it is pressed.', 'PR-DISKO-1.7, PR-DISKO-1.4', ''),
  ('UX-DGAME-53', 'A game started from a games folder the player took out: the same card with the game\'s name, and his line "Not in your games folders. Saves won\'t sync."', 'PR-DISKO-1.4, PR-GAME-1.1', ''),
  ('UX-DGAME-54', 'In both cases he carries the gray mark, and at the edge his strip is broken into pieces, as for a game that is missing on the server (UX-DGAME-49). No other game and no other game\'s save is named. Once the game is known, the bubble is the usual one.', 'PR-DISKO-1.4, PR-DISKO-1.7', ''),
  ('UX-DGAME-55', 'While the emulator was not yet seen to save on this device, a save that is the server\'s too is not called synced: the line is "Not synced · Save once in the game". After the next save in the game it is "Synced".', 'PR-SYNC-5', ''),
 ], [('disko', '14', 'A game he cannot name'), ('disko', '15', 'A game from a folder the player took out')]),
 ('The Sync button', [
  ('UX-DGAME-23', '"Sync" in a game syncs that game only, never the whole library.', 'PR-DISKO-1.3', ''),
  ('UX-DGAME-24', 'While it runs, the badge on Disko shows the turning mark, then the arrow when a save moves, then the tick (UX-DEMU-69, UX-DEMU-03, UX-DEMU-04).', 'PR-SCREEN-2, PR-DISKO-1.9', ''),
  ('UX-DGAME-25', 'While he is at work the moving bar stands in the place of the button (UX-DGAME-08). The button is not shown in the action form.', 'PR-DISKO-1', ''),
 ]),
 ('When a thing appears and when it goes', [
  ('UX-DGAME-26', 'A save that is found, then uploading, then synced, comes when the emulator writes a save or when the emulator is left. Disko is the first place it is seen.', 'PR-SYNC-2', ''),
  ('UX-DGAME-27', 'After a game is left, its save is on the server and Disko says so in under five seconds.', 'PR-SYNC-2.1', ''),
  ('UX-DGAME-28', 'After the emulator is left Disko stays for three seconds, and until its saves have been looked at. When a save is on its way he stays until it is synced and the tick was shown, for twenty seconds at most. Then he goes.', 'PR-SYNC-2', ''),
  ('UX-DGAME-29', 'A newer save comes when another handheld\'s save arrives while this emulator is open. It is not put in place while the emulator is on the screen. If the game writes a save before "Restart", the two are two different saves and the player picks (UX-DGAME-16). If the emulator is left without "Restart", the newer save is put in place then, and the red badge goes.', 'PR-DISKO-1.5', ''),
  ('UX-DGAME-30', 'Two different saves come at the first check after a handheld that was offline is back. The player meets them at Disko, on opening the game.', 'PR-SAFE-2', ''),
  ('UX-DGAME-31', 'A choice that is found while no emulator is open does not wait for Disko. It is a notification (UX-NOTE-03) and stands in the bottom card of the app\'s pages. At Disko it is met when that emulator is opened.', '', ''),
  ('UX-DGAME-32', 'What needs the player stays, red, until it is answered (UX-DEMU-06).', 'PR-DISKO-1', ''),
  ('UX-DGAME-33', 'The same state stands on the app\'s pages in the bottom card, in the same form, and can be answered there too (UX-ALL-34, UX-HOME-18).', 'PR-SCREEN-2', ''),
 ]),
 ('What a press does', [
  ('UX-DGAME-34', 'Over an emulator Disko is opened, answered and closed by touch only. His bubbles carry no button letters.', 'PR-SCREEN-7', ''),
  ('UX-DGAME-35', 'A tap on Disko opens the bubble.', 'PR-DISKO-1', ''),
  ('UX-DGAME-36', 'A tap anywhere else closes the bubble. That tap is not passed to the emulator.', 'PR-DISKO-1', ''),
  ('UX-DGAME-37', 'Closed, he is at rest again, gray. A red badge stays while something still needs the player.', 'PR-DISKO-1', ''),
  ('UX-DGAME-38', 'A second tap on Disko closes the bubble, the same as a tap anywhere else.', '', ''),
 ]),
 ('What is not there', [
  ('UX-DGAME-39', 'For a game that is missing on the server the bubble has nothing about its save: no tick, no "Sync", and no other game (UX-DGAME-48).', 'PR-DISKO-1.4', ''),
  ('UX-DGAME-40', 'The bubble has nothing that deletes a save.', 'PR-SAFE-4.1', ''),
  ('UX-DGAME-41', 'There is no way from Disko to a game\'s earlier saves. Earlier saves are on the game\'s page in the app.', 'PR-SAFE-5', ''),
 ]),
 ('Empty and first moments', [
  ('UX-DGAME-42', 'While the emulator shows its own menu Disko speaks of the emulator (UX-DEMU-19 to UX-DEMU-26). In the first four seconds after it was opened he does not yet say that he cannot tell the game.', 'PR-DISKO-1.7', ''),
  ('UX-DGAME-43', 'For a game that has no save yet the status form shows the game\'s cover and name and the line "No save yet".', '', ''),
  ('UX-DGAME-46', 'For a game with no save yet the mark is the gray one, and "Sync" stands at the foot. When the emulator writes the first save, the line says "Save found", and the save goes up (UX-DGAME-08).', '', ''),
 ], [('disko', '9', 'A game with no save yet')]),
]),
]
