# Flow sheets. Same form as 01_setup.py, plus decisions: ('?', 'Question?', [(answer, what follows, key of next sheet or None)]).
# Every sheet has a drawing of its own state. Two sheets share a drawing only where they are the same screen reached two ways.
NAME = 'disko'
SET = ('Disko, over an emulator', [
 ('d5a', 'Disko at rest: resting', 'disko-rest', '8', [
  (None, 0, 'Taps Disko. The emulator is open and no game runs', 'His bubble opens with the last three saves synced in this emulator', 'd1a'),
  (None, 0, 'Taps Disko. A game is running', 'His bubble opens and is about that game', 'dg1'),
  (None, 0, 'Taps Disko while a save of the game is moving', 'His bubble opens with the line "Uploading" or "Downloading", and the moving bar in the place of Sync', 'dg2'),
  (None, 0, 'Taps Disko. The game is missing on the server', 'His bubble opens with the game\'s name, its console and the line that it is not on the server', 'dg6'),
  (None, 0, 'Taps Disko. A game has run for about ten seconds, and nothing has named it', 'His bubble opens with "Unknown game" and the line that he cannot tell which game it is', 'dg7'),
  (None, 0, 'Moves Disko to another place', 'He is moved by dragging, along the left or the right side of the screen. He stays where he is put, also the next time. Syncing goes on', None),
  (None, 0, 'Drags Disko against the edge of the screen', 'He becomes the see-through strip there until the emulator is left. Syncing goes on', 'd6a'),
  ('?', 'Game played missing on the server?', [
   ('yes', 'His badge is the gray mark. He stays gray and does not open by himself', 'd5f'),
   ('no', 'Nothing changes', None)]),
  ('?', 'Emulator wrote a save?', [
   ('yes', 'His badge is the turning mark. He stays gray', 'd5e'),
   ('no', 'Nothing changes', None)]),
  ('?', 'Save or save state moving?', [
   ('yes', 'His badge is an arrow, up or down, and it moves', 'd5c'),
   ('no', 'He is resting: gray, see-through, no badge', None)]),
  ('?', 'Save reached the server?', [
   ('yes', 'His badge is a tick, shown once for three seconds. Then he is resting again', 'd5d'),
   ('server not reached, or sync failed', 'The app tries again by itself. Disko has the gray mark while a save waits, and rests otherwise. The reason is in the app\'s bottom card. He shows needs you only for what the player can do something about', None)]),
  ('?', 'Something needs the player?', [
   ('yes', 'His badge is red and stays. He does not open by himself', 'd5b'),
   ('no', 'Nothing changes', None)]),
  ('?', 'Game closed, emulator still open?', [
   ('yes', 'No game runs any more, so he speaks of the emulator only. His bubble is the emulator\'s', 'd1a'),
   ('no', 'His bubble stays about that game', None)]),
  ('?', 'Emulator left?', [
   ('yes', 'With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between', None),
   ('no', 'He stays at the edge of the screen', None)]),
  ('?', 'May Disko appear over this emulator?', [
   ('yes', 'He is there, at rest', None),
   ('turned off in Settings', 'He is not shown. Syncing goes on. What needs the player is a notification', None),
   ('may not appear', 'What needs the player is a notification', None)])]),
 ('d5e', 'Disko at rest: a save found', 'disko-rest', '25', [
  (None, 0, 'Taps Disko. A game is running', 'His bubble opens with the line "Save found" and the moving bar in the place of Sync', 'dg5'),
  (None, 0, 'Taps Disko. The emulator is open and no game runs', 'His bubble opens with the saves synced in this emulator and the moving bar at its foot', 'd1c'),
  (None, 0, 'Drags Disko against the edge of the screen', 'He becomes the strip there, with the light running along it', 'd6c'),
  ('?', 'Save on its way?', [
   ('yes', 'His badge is the arrow', 'd5c'),
   ('not yet', 'The mark goes on turning', None),
   ('server not reached, or sync failed', 'The app tries again by itself. Disko has the gray mark while a save waits, and rests otherwise. The reason is in the app\'s bottom card', 'd5a'),
   ('it looks wrong, or there are two', 'His badge is red', 'd5b')])]),
 ('d5c', 'Disko at rest: moving', 'disko-rest', '9', [
  (None, 0, 'Taps Disko. A game is running', 'His bubble opens with the line "Uploading" or "Downloading", and the moving bar in the place of Sync', 'dg2'),
  (None, 0, 'Taps Disko. The emulator is open and no game runs', 'His bubble opens with the saves synced in this emulator. The moving bar stands in the place of Sync', 'd1c'),
  (None, 0, 'Drags Disko against the edge of the screen', 'He becomes the strip there, with the light running along it', 'd6c'),
  ('?', 'Save reached the server?', [
   ('yes', 'His badge is a tick, shown once for three seconds', 'd5d'),
   ('not yet', 'The arrow stays, up or down', None),
   ('server not reached, or sync failed', 'The app tries again by itself. Disko has the gray mark while a save waits, and rests otherwise. The reason is in the app\'s bottom card', 'd5a')]),
  ('?', 'Something needs the player?', [
   ('yes', 'His badge is red and stays. He carries one badge at most, so it is red while the save moves', 'd5b'),
   ('no', 'The arrow stays', None)]),
  ('?', 'Emulator left?', [
   ('yes', 'With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between', None),
   ('no', 'He stays at the edge of the screen', None)])]),
 ('d5d', 'Disko at rest: done', 'disko-rest', '10', [
  (None, 0, 'Taps Disko. A game is running', 'His bubble opens and is about that game. Its line says Synced', 'dg1'),
  (None, 0, 'Taps Disko. The emulator is open and no game runs', 'His bubble opens, and the save that arrived is the newest card', 'd1a'),
  (None, 0, 'Drags Disko against the edge of the screen', 'He becomes the strip there, green until the three seconds are over', 'd6d'),
  ('?', 'Three seconds over?', [
   ('yes', 'The tick goes. He is resting again', 'd5a'),
   ('no', 'The tick stays', None)]),
  ('?', 'Another save moving?', [
   ('yes', 'His badge is an arrow, up or down, and it moves', 'd5c'),
   ('no', 'Nothing changes', None)]),
  ('?', 'Something needs the player?', [
   ('yes', 'His badge is red and stays. He does not open by himself', 'd5b'),
   ('no', 'Nothing changes', None)]),
  ('?', 'Emulator left?', [
   ('yes', 'With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between', None),
   ('no', 'He stays at the edge of the screen', None)])]),
 ('d5f', 'Disko at rest: the game is missing on the server', 'disko-rest', '29', [
  (None, 0, 'Taps Disko', 'His bubble opens with the game\'s name, its console and the line that it is not on the server', 'dg6'),
  (None, 0, 'Drags Disko against the edge of the screen', 'He becomes the strip there, broken into pieces', 'd6e'),
  ('?', 'Game writes a save?', [
   ('yes', 'The save stays on this device. It is not sent, and the gray mark stays', None),
   ('no', 'The gray mark stays', None)]),
  ('?', 'Server has the game now?', [
   ('yes', 'The gray mark goes. He shows how its save stands, as for any game', 'd5a'),
   ('no', 'The gray mark stays while the game runs', None)]),
  ('?', 'Game closed, emulator still open?', [
   ('yes', 'The gray mark goes. He speaks of the emulator only', 'd5a'),
   ('no', 'The gray mark stays', None)])]),
 ('d5b', 'Disko at rest: needs you', 'disko-rest', '11', [
  (None, 0, 'Taps Disko. A game is running and a newer save is found', 'His bubble opens with the newer save and Restart', 'dg3'),
  (None, 0, 'Taps Disko. A game is running and it has two different saves', 'His bubble opens with the two saves as tiles', 'dg4'),
  (None, 0, 'Taps Disko. No game runs and a save of this emulator needs the player', 'His bubble opens with that game\'s card apart on top', 'd1b'),
  (None, 0, 'Taps Disko. The emulator is locked by Android', 'The emulator\'s bubble opens, with Unlock', 'd7a'),
  (None, 0, 'Taps Disko. No new saves come from the emulator\'s folder', 'The emulator\'s bubble opens, with Choose', 'd7b'),
  (None, 0, 'Taps Disko. The emulator\'s saves are found in more than one folder', 'The emulator\'s bubble opens, with Choose', 'dn4'),
  (None, 0, 'Taps Disko. The emulator\'s save folder cannot be reached', 'The emulator\'s bubble opens, with Choose', 'dn5'),
  (None, 0, 'Taps Disko. A game is running and its save is held back', 'His bubble opens with the same tiles as two different saves, and the line that names what looks wrong', 'dn6'),
  (None, 0, 'Drags Disko against the edge of the screen', 'The strip is solid red and slightly wider', 'd6b'),
  ('?', 'Matter answered?', [
   ('yes, here or on the app\'s pages', 'The red badge goes when the check after the answer finds nothing left to ask. He is resting again', 'd5a'),
   ('no', 'The red badge stays, also after his bubble is closed', None)]),
  ('?', 'Save moving while he needs you?', [
   ('yes', 'The badge stays red. He carries one badge at most', None),
   ('no', 'The red badge stays', None)])]),
 ('d6a', 'At the edge: nothing needs you', 'disko-rest', '12', [
  (None, 0, 'Touches the see-through strip, or slides a finger on it', 'Disko comes out, at rest, and he stays out until the emulator is left', 'd5a'),
  (None, 0, 'Slides up or down along the edge', 'The strip moves there. It never stands in the middle quarter of the edge', 'dr31'),
  (None, 0, 'Swipes in the handheld\'s own menu, from the middle of the edge', 'That menu opens as always. Disko is not touched', None),
  ('?', 'Save found, or moving?', [
   ('yes', 'A light runs along the strip until the save is there', 'd6c'),
   ('no', 'Nothing changes', None)]),
  ('?', 'Game played missing on the server?', [
   ('yes', 'The strip is broken into pieces', 'd6e'),
   ('no', 'Nothing changes', None)]),
  ('?', 'Something needs the player?', [
   ('yes', 'The strip turns solid red and slightly wider', 'd6b'),
   ('no', 'The strip stays see-through, with no outline', None)]),
  ('?', 'Emulator left?', [
   ('yes', 'With nothing saved the strip stays five seconds. With a save on its way it stays until it was green. Then it goes', None),
   ('no', 'The strip stays', None)])]),
 ('d6c', 'At the edge: at work', 'disko-rest', '26', [
  (None, 0, 'Taps the strip', 'Disko comes out, with his badge, and he stays out', 'd5c'),
  ('?', 'Save there?', [
   ('yes', 'The strip is green for three seconds', 'd6d'),
   ('not yet', 'The light goes on running', None),
   ('server not reached, or sync failed', 'The strip is broken into pieces until the save is there. The app tries again by itself', 'd6e')]),
  ('?', 'Something needs the player?', [
   ('yes', 'The strip turns solid red and slightly wider', 'd6b'),
   ('no', 'The light goes on running', None)])]),
 ('d6d', 'At the edge: done', 'disko-rest', '27', [
  (None, 0, 'Taps the strip', 'Disko comes out, with the tick, and he stays out', 'd5d'),
  ('?', 'Three seconds over?', [
   ('yes', 'The strip is see-through again', 'd6a'),
   ('no', 'The strip stays green', None)])]),
 ('d6e', 'At the edge: the game is missing on the server', 'disko-rest', '30', [
  (None, 0, 'Taps the broken strip', 'Disko comes out, with the gray mark, and he stays out', 'd5f'),
  ('?', 'Server has the game now?', [
   ('yes', 'The strip is whole again', 'd6a'),
   ('no', 'The strip stays in pieces while the game runs', None)]),
  ('?', 'Game closed, emulator still open?', [
   ('yes', 'The strip is whole again. He speaks of the emulator only', 'd6a'),
   ('no', 'The strip stays in pieces', None)])]),
 ('d6b', 'At the edge: needs you', 'disko-rest', '13', [
  (None, 0, 'Taps the red strip', 'Disko comes out, with the red badge, and he stays out', 'd5b'),
  ('?', 'Matter answered on the app\'s pages?', [
   ('yes', 'The strip is see-through again when the check after the answer finds nothing left to ask', 'd6a'),
   ('no', 'The strip stays red', None)])]),
 ('d1a', 'Emulator open, no game: the last three saves', 'disko-rest', '14', [
  ('Sync', 0, 'Taps Sync', 'Everything of this emulator is synced. The moving bar stands in the place of Sync until it is done. His badge shows the turning mark, the arrow when a save moves, and then the tick. The list stays as it is, and a save that arrives is the newest card and stands first', 'd1c'),
  (None, 0, 'Taps a synced card', 'Nothing. The card is complete in itself and leads nowhere', None),
  (None, 0, 'Taps anywhere else', 'The bubble closes. The tap is not passed to the emulator. He is at rest again, gray', 'd5a'),
  (None, 0, 'Taps Disko a second time', 'The bubble closes. A tap anywhere else closes it too', 'd5a'),
  ('?', 'Three saves synced in this emulator?', [
   ('yes', 'The three newest are shown, the newest first', None),
   ('fewer than three', 'The bubble holds as many cards as there are', 'dn1'),
   ('none, and that is known', 'The bubble says "No saves yet"', 'dn2'),
   ('that is not known', 'The line in its place is "Not synced" with the reason, such as "Server not reached", "Paused", "Sync off" or "Save once in the game"', None),
   ('a game is missing on the server', 'It is not among the cards', None)]),
  ('?', 'A save needs the player?', [
   ('yes', 'Its card stands apart on top, and the two newest synced saves follow', 'd1b'),
   ('no', 'The list stays as it is', None)]),
  ('?', 'Emulator itself needs the player?', [
   ('locked by Android', 'The emulator\'s bubble stands alone. No games are listed', 'd7a'),
   ('no new saves', 'The emulator\'s bubble stands alone. No games are listed', 'd7b'),
   ('saves found in more than one folder', 'The emulator\'s bubble stands alone. No games are listed', 'dn4'),
   ('folder cannot be reached', 'The emulator\'s bubble stands alone. No games are listed', 'dn5'),
   ('no', 'The list is shown', None)]),
  ('?', 'Game started and known?', [
   ('yes', 'His bubble is about that game, whichever way it was started, before it has made a save', 'dg1'),
   ('started, and he cannot tell which', 'The bubble says so', 'dg7'),
   ('from outside the games folder', 'The bubble names the game and says that it is not in the games folder', 'dg8'),
   ('no', 'He speaks of the emulator only', None)]),
  ('?', 'Server reached?', [
   ('yes', 'A save that is synced is the newest card and stands first', None),
   ('no, or sync failed', 'The list stays as it is. Disko has the gray mark while a save waits, and rests otherwise. The reason is in the app\'s bottom card', None)]),
  ('?', 'Way to a game\'s earlier saves?', [
   ('from Disko', 'There is none. Earlier saves are on the game\'s page in the app', None)]),
  ('?', 'Emulator left?', [
   ('yes', 'With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between', None),
   ('no', 'He stays', None)])]),
 ('d1c', 'Emulator open, no game: Sync was pressed', 'disko-rest', '28', [
  (None, 0, 'Taps the moving bar', 'Nothing. He is at work already', None),
  (None, 0, 'Taps anywhere else', 'The bubble closes. The sync goes on, and his badge shows it', 'd5e'),
  ('?', 'Everything of the emulator synced?', [
   ('yes', 'Sync is back in the place of the bar. His badge is a tick for three seconds', 'd1a'),
   ('not yet', 'The bar goes on moving', None),
   ('server not reached, or sync failed', 'Sync is back. The app tries again by itself, and the reason is in the app\'s bottom card', 'd1a')])]),
 ('d1b', 'Emulator open, no game: a save needs you', 'disko-rest', '15', [
  ('Two different saves', 0, 'Taps the card on top', 'That game\'s choice opens in the same bubble', 'd4b'),
  ('Sync', 0, 'Taps Sync', 'Everything of this emulator is synced. His badge stays red. The card on top stays until it is answered', None),
  (None, 0, 'Taps a synced card', 'Nothing. Only a card that needs the player can be tapped', None),
  (None, 0, 'Taps anywhere else', 'The bubble closes. The tap is not passed to the emulator. The red badge stays', 'd5b'),
  ('?', 'What does the card on top say?', [
   ('two different saves', 'A tap opens the two saves as tiles', 'd4b'),
   ('a newer save', 'A tap opens his line and the save with Restart', 'dg3'),
   ('a save held back', 'The card names what looks wrong, as in "Older save". A tap opens the same tiles as for two different saves, the second being the save last synced', 'dn11'),
   ('several games at once', 'The newest stands on top and the others follow as cards that can be pressed, before the synced ones. The bubble still holds three cards', 'dn3')]),
  ('?', 'Matter answered on the app\'s pages?', [
   ('yes', 'The card on top goes when the check after the answer finds nothing left to ask. The three newest synced saves are shown', 'd1a'),
   ('no', 'The card stays on top, red', None)]),
  ('?', 'That game started?', [
   ('yes', 'His bubble is about that game, with the same choice', 'dg4'),
   ('no', 'The list stays', None)])]),
 ('d4a', 'Tapping the card that needs you: the list', 'disko-rest', '15', [
  ('Two different saves', 0, 'Taps the card that needs the player', 'The card stays where it is. The synced cards slide out and the choice slides in under it, in one short movement. The bubble keeps its place and its width, and the header\'s icon becomes Back', 'd4b'),
  ('Sync', 0, 'Taps Sync', 'Every save of this emulator is looked at now. The moving bar stands in the place of Sync until it is done', None),
  (None, 0, 'Taps a synced card', 'Nothing', None),
  (None, 0, 'Taps anywhere else', 'The bubble closes. The red badge stays', 'd5b'),
  ('?', 'Sync at the foot of the list?', [
   ('yes', 'Sync stands at the foot of the list. It is not in the choice', 'd1b')])]),
 ('d4b', 'Tapping the card that needs you: the choice', 'disko-rest', '16', [
  ('Save · Today, 11:10 AM', 0, 'Taps the tile of the save from this device', 'That save is picked and kept. Nothing is overwritten before the pick, and both saves stay in the game\'s history. The bubble closes. The save goes up, and his badge shows the arrow at once and then the tick', 'd5c'),
  ('Save · Today, 11:02 AM', 0, 'Taps the tile of the save from the other device', 'That save is picked and kept. Both saves stay in the game\'s history. The bubble closes. The emulator closes and opens again, so that the picked save is put in place', None),
  (None, 0, 'Taps Back, the arrow in the bubble\'s header', 'The list is shown again, with the card on top', 'd1b'),
  (None, 0, 'Taps anywhere else', 'The bubble closes. Nothing is picked and nothing is overwritten. The red badge stays', 'd5b'),
  ('?', 'Which choice is it?', [
   ('two different saves', 'His line and the two saves as tiles. Sync is not there', None),
   ('a newer save', 'His line and the save with Restart', 'dg3'),
   ('a save held back', 'The same tiles, with the line that names what looks wrong and his line "Pick the one to play. Both are kept." The first tile is the save on this device, the second the save last synced', 'dn11')])]),
 ('d7a', 'The emulator needs you: locked by Android', 'disko-rest', '17', [
  ('Unlock', 0, 'Taps Unlock', 'PixelRelay opens on the Unlock page', None),
  (None, 0, 'Taps anywhere else', 'The bubble closes. The tap is not passed to the emulator. The red badge stays', 'd5b'),
  ('?', 'Emulator unlocked?', [
   ('yes', 'The red badge goes. His bubble is the list of saves again', 'd1a'),
   ('no', 'This bubble is the only one, also with a game running. No games are listed, because none of them is syncing', None)]),
  ('?', 'Sync in the emulator\'s bubble?', [
   ('no', 'Sync is not shown in the emulator\'s bubble that asks for Unlock or Choose', None)])]),
 ('d7b', 'The emulator needs you: no new saves', 'disko-rest', '18', [
  ('Choose', 0, 'Taps Choose', 'PixelRelay opens on this emulator\'s save folder page', None),
  (None, 0, 'Taps anywhere else', 'The bubble closes. The tap is not passed to the emulator. The red badge stays', 'd5b'),
  ('?', 'Why is the folder in doubt?', [
   ('five openings, no new save seen', 'This bubble comes, with the folder under the name. The openings are at least twelve hours apart. Before that nothing is shown', None),
   ('saves found in 2 folders', 'The same bubble with Choose. The line under the name is "Found in 2 folders", and his line is "Its saves are in more than one folder."', 'dn4'),
   ('folder cannot be reached', 'The same bubble with Choose. The line under the name is "Cannot be reached", and his line is "I can\'t reach this folder."', 'dn5')]),
  ('?', 'Folder chosen in PixelRelay?', [
   ('yes', 'The red badge goes when the check after the answer finds nothing left to ask', 'd1a'),
   ('no', 'The red badge stays', None)]),
  ('?', 'Sync in the emulator\'s bubble?', [
   ('no', 'Sync is not shown in the emulator\'s bubble that asks for Unlock or Choose', None)])]),
 ('dg1', 'A game: synced', 'disko', '2', [
  ('Sync', 0, 'Taps Sync', 'Only this game is synced, never the whole library. At once the line says "Checking" and the bar moves in the place of Sync, also while the game runs', 'dn7'),
  (None, 0, 'Taps anywhere else', 'The bubble closes. The tap is not passed to the emulator. He is at rest again, gray', 'd5a'),
  (None, 0, 'Taps Disko a second time', 'The bubble closes. A tap anywhere else closes it too', 'd5a'),
  ('?', 'Emulator wrote a save?', [
   ('yes', 'The line says "Save found", and the moving bar stands in the place of Sync', 'dg5'),
   ('no', 'The line stays: Synced, and the time', None)]),
  ('?', 'Newer save arrived from elsewhere?', [
   ('yes', 'It is not put in place while the emulator is on the screen. His badge is red, and the bubble asks for Restart', 'dg3'),
   ('no', 'Nothing changes', None)]),
  ('?', 'Two different saves found?', [
   ('yes, at the first check after being offline', 'His badge is red, and the bubble asks for a pick', 'dg4'),
   ('no', 'Nothing changes', None)]),
  ('?', 'How does the save stand otherwise?', [
   ('held back', 'His badge is red. The bubble has the same tiles as two different saves, and the line that names what looks wrong', 'dn6'),
   ('being checked', 'The line is "Checking"', 'dn7'),
   ('waiting for the server, or server not reached', 'The line is "Not synced · Server not reached". Disko has the gray mark while a save waits, and rests otherwise. The reason is in the app\'s bottom card', 'dn8'),
   ('the sync failed', 'The line is "Not synced · Sync failed". The app tries again by itself. Disko has the gray mark while a save waits, and rests otherwise. The reason is in the app\'s bottom card', 'dn10'),
   ('the server has a save, and it is not known yet where the emulator saves', 'The line is "Not synced · Save once in the game"', None),
   ('the game has no save yet', 'The bubble shows the game\'s cover and name and the line "No save yet"', 'dn9')]),
  ('?', 'Way to the game\'s earlier saves?', [
   ('from Disko', 'There is none. Earlier saves are on the game\'s page in the app', None)]),
  ('?', 'Game closed, emulator still open?', [
   ('yes', 'No game runs any more, so he speaks of the emulator only. His bubble is the emulator\'s', 'd1a'),
   ('no', 'The bubble stays about this game', None)]),
  ('?', 'Emulator left?', [
   ('yes', 'With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between', None),
   ('no', 'He stays', None)])]),
 ('dg5', 'A game: a save found', 'disko', '11', [
  (None, 0, 'Taps anywhere else', 'The bubble closes. The mark on Disko goes on turning', 'd5e'),
  (None, 0, 'Taps the moving bar', 'Nothing. He is at work already', None),
  ('?', 'What follows?', [
   ('the save goes up', 'The line says "Uploading", and the mark is the arrow', 'dg2'),
   ('server not reached', 'The line is "Not synced · Server not reached", and Sync is back', 'dn8'),
   ('the save looks wrong', 'His badge is red, and the bubble asks for a pick, naming what looks wrong', 'dn6'),
   ('another device has a different one', 'His badge is red, and the bubble asks for a pick', 'dg4')])]),
 ('dg2', 'A game: a save is moving', 'disko', '3', [
  (None, 0, 'Taps anywhere else', 'The bubble closes. The save goes on moving, and his badge is the arrow. Nothing in this bubble has to be tapped: the moving bar stands in the place of Sync', 'd5c'),
  ('?', 'Save reached the server?', [
   ('yes', 'The line says Synced, with the time. The mark is the tick, and Sync is back', 'dg1'),
   ('not yet', 'The line stays "Uploading" or "Downloading", with the arrow, and the bar goes on moving', None),
   ('server not reached', 'The line is "Not synced · Server not reached". Disko has the gray mark while a save waits, and rests otherwise. The reason is in the app\'s bottom card', 'dn8'),
   ('sync failed', 'The line is "Not synced · Sync failed". The app tries again by itself. Disko has the gray mark while a save waits, and rests otherwise. The reason is in the app\'s bottom card', 'dn10')]),
  ('?', 'Emulator left while it moves?', [
   ('yes', 'With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between', None),
   ('no', 'He stays', None)])]),
 ('dg6', 'A game: missing on the server', 'disko', '12', [
  (None, 0, 'Taps the game or his line', 'Nothing. There is nothing to press in this bubble', None),
  (None, 0, 'Taps anywhere else', 'The bubble closes. The tap is not passed to the emulator. The gray mark stays', 'd5f'),
  (None, 0, 'Taps Disko a second time', 'The bubble closes. A tap anywhere else closes it too', 'd5f'),
  ('?', 'Server has the game now?', [
   ('yes', 'The bubble is the usual one for a game', 'dg1'),
   ('no', 'The bubble says the same', None)]),
  ('?', 'Game closed, emulator still open?', [
   ('yes', 'He speaks of the emulator only', 'd1a'),
   ('no', 'The bubble stays about this game', None)])]),
 ('dg3', 'A game: a newer save found', 'disko', '4', [
  ('Restart', 0, 'Taps Restart', 'The bubble closes. The emulator closes and opens again, so that the newer save is put in place, and his badge is the arrow until that is over. It is never restarted unasked', None),
  ('Save · Today, 11:02 AM', 0, 'Taps the tile, beside Restart', 'Nothing. Only Restart is pressed, not the tile', None),
  (None, 0, 'Taps anywhere else', 'The bubble closes. The newer save is not put in place while the emulator is on the screen. The red badge stays. Sync is not in this bubble', 'd5b'),
  (None, 0, 'Taps Back in the header, when the bubble was opened from the emulator\'s list', 'The list is shown again', 'd1b'),
  ('?', 'Can the app reach the emulator?', [
   ('yes, Unlock is done and it is connected', 'His line says that Restart closes the emulator to load the save', None),
   ('no', 'His line is "Found a newer save. Close RetroArch to load it." There is no Restart', None)]),
  ('?', 'Game writes a save before Restart?', [
   ('yes', 'The two are two different saves, and the player picks. Nothing is overwritten', 'dg4'),
   ('no', 'The bubble stays as it is, red', None)]),
  ('?', 'Emulator left without Restart?', [
   ('yes', 'The newer save is put in place then, and the red badge goes', None),
   ('no', 'The newer save waits. It is not put in place', None)])]),
 ('dg4', 'A game: two different saves', 'disko', '5', [
  ('Save · Today, 11:10 AM', 0, 'Taps the tile of this device\'s save', 'That save is picked and kept. Nothing is overwritten before the pick, and both saves stay in the game\'s history. The bubble closes. The save goes up, and his badge shows the arrow at once and then the tick', 'd5c'),
  ('Save · Today, 11:02 AM', 0, 'Taps the tile of the other device\'s save', 'That save is picked and kept. Both saves stay in the game\'s history. The bubble closes. The emulator closes and opens again, so that the picked save is put in place', None),
  (None, 0, 'Taps anywhere else', 'The bubble closes. Nothing is picked and nothing is overwritten. The red badge stays. Sync is not in this bubble, and a tile has no button', 'd5b'),
  ('?', 'Will the emulator be closed?', [
   ('yes, for the other device\'s save', 'His line ends with "This closes RetroArch."', None),
   ('no', 'That sentence is not there', None)]),
  ('?', 'Answered on the app\'s pages?', [
   ('yes, in the bottom card', 'It is answered here too. The red badge goes when the check after the answer finds nothing left to ask', 'dg1'),
   ('no', 'The choice waits, red', None)]),
  ('?', 'Game writes a save before the pick?', [
   ('yes', 'Nothing is overwritten. The tile of this device shows the save just written, and the choice waits', None),
   ('no', 'The two tiles stay', None)]),
  ('?', 'Found while no emulator is open?', [
   ('yes', 'It does not wait for Disko. It is a notification and stands in the bottom card of the app\'s pages. At Disko it is met when this emulator is opened', None),
   ('no', 'The player meets it at Disko, on opening the game', None)]),
  ('?', 'Is the save held back?', [
   ('yes', 'In the place of "Two different saves" stands the line that names what looks wrong, as in "Older save". His line is "Pick the one to play. Both are kept." The first tile is the save on this device, the second the save last synced', 'dn6'),
   ('no', 'The bubble is as drawn', None)])]),
 ('dn1', 'Emulator open, no game: fewer than three saves', 'disko-rest', '19', [
  ('Sync', 0, 'Taps Sync', 'Everything of this emulator is synced. The moving bar stands in the place of Sync until it is done. His badge shows the turning mark, the arrow when a save moves, and then the tick', None),
  (None, 0, 'Taps the synced card', 'Nothing. The card is complete in itself and leads nowhere', None),
  (None, 0, 'Taps anywhere else', 'The bubble closes. The tap is not passed to the emulator. He is at rest again, gray', 'd5a'),
  (None, 0, 'Taps Disko a second time', 'The bubble closes. A tap anywhere else closes it too', 'd5a'),
  ('?', 'Another save synced in this emulator?', [
   ('yes', 'It is the newest card and stands first. From three on, the three newest are shown', 'd1a'),
   ('no', 'The bubble holds as many cards as there are', None)]),
  ('?', 'A save needs the player?', [
   ('yes', 'Its card stands apart on top, and the synced cards follow', 'd1b'),
   ('no', 'The list stays as it is', None)]),
  ('?', 'Emulator itself needs the player?', [
   ('locked by Android', 'The emulator\'s bubble stands alone. No games are listed', 'd7a'),
   ('no new saves', 'The emulator\'s bubble stands alone. No games are listed', 'd7b'),
   ('saves found in more than one folder', 'The emulator\'s bubble stands alone. No games are listed', 'dn4'),
   ('folder cannot be reached', 'The emulator\'s bubble stands alone. No games are listed', 'dn5'),
   ('no', 'The list is shown', None)]),
  ('?', 'Game started and known?', [
   ('yes', 'His bubble is about that game, whichever way it was started, before it has made a save', 'dg1'),
   ('started, and he cannot tell which', 'The bubble says so', 'dg7'),
   ('from outside the games folder', 'The bubble names the game and says that it is not in the games folder', 'dg8'),
   ('no', 'He speaks of the emulator only', None)]),
  ('?', 'Emulator left?', [
   ('yes', 'With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between', None),
   ('no', 'He stays', None)])]),
 ('dn2', 'Emulator open, no game: no saves yet', 'disko-rest', '20', [
  ('Sync', 0, 'Taps Sync', 'Everything of this emulator is looked at now. With no save found the bubble stays as it is', None),
  (None, 0, 'Taps the line "No saves yet"', 'Nothing. The line leads nowhere', None),
  (None, 0, 'Taps anywhere else', 'The bubble closes. The tap is not passed to the emulator. He is at rest again, gray', 'd5a'),
  (None, 0, 'Taps Disko a second time', 'The bubble closes. A tap anywhere else closes it too', 'd5a'),
  ('?', 'First save synced in this emulator?', [
   ('yes', 'Its card stands in the place of the line', 'dn1'),
   ('no', 'The bubble says "No saves yet"', None)]),
  ('?', 'Game started and known?', [
   ('yes, and it has no save yet', 'His bubble is about that game, with the line "No save yet"', 'dn9'),
   ('yes, and it has a save', 'His bubble is about that game', 'dg1'),
   ('no', 'He speaks of the emulator only', None)]),
  ('?', 'Emulator itself needs the player?', [
   ('locked by Android', 'The emulator\'s bubble stands alone', 'd7a'),
   ('no new saves', 'The emulator\'s bubble stands alone', 'd7b'),
   ('saves found in more than one folder', 'The emulator\'s bubble stands alone', 'dn4'),
   ('folder cannot be reached', 'The emulator\'s bubble stands alone', 'dn5'),
   ('no', 'This bubble is shown', None)]),
  ('?', 'Emulator left?', [
   ('yes', 'With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between', None),
   ('no', 'He stays', None)])]),
 ('dn3', 'Emulator open, no game: two games need you', 'disko-rest', '21', [
  ('Two different saves', 0, 'Taps the first card on top', 'That game\'s choice opens in the same bubble: his line and the two saves as tiles', 'd4b'),
  ('Blank save', 0, 'Taps the second card on top', 'That game\'s choice opens in the same bubble: the same tiles, with his line "Pick the one to play. Both are kept." The first tile is the save on this device, the second the save last synced', 'dn11'),
  ('Sync', 0, 'Taps Sync', 'Everything of this emulator is synced. His badge stays red. The cards on top stay until they are answered', None),
  (None, 0, 'Taps the synced card', 'Nothing. Only a card that needs the player can be tapped', None),
  (None, 0, 'Taps anywhere else', 'The bubble closes. The tap is not passed to the emulator. The red badge stays', 'd5b'),
  ('?', 'In which order do the cards stand?', [
   ('two games', 'The newest matter stands on top and the other follows. One synced card stands under them', None),
   ('three games or more', 'The bubble still holds three cards: the three newest that need the player. No synced card is shown', None)]),
  ('?', 'One of them answered?', [
   ('yes, one', 'Its card goes when the check after the answer finds nothing left to ask. The other stays on top, and the two newest synced saves follow', 'd1b'),
   ('yes, both', 'The three newest synced saves are shown. The red badge goes', 'd1a'),
   ('no', 'Both cards stay on top, red', None)]),
  ('?', 'One of those games started?', [
   ('the one with two different saves', 'His bubble is about that game, with the same choice', 'dg4'),
   ('the one with the save held back', 'His bubble is about that game, with the same choice', 'dn6'),
   ('no', 'The list stays', None)])]),
 ('dn4', 'The emulator needs you: saves in more than one folder', 'disko-rest', '22', [
  ('Choose', 0, 'Taps Choose', 'PixelRelay opens on this emulator\'s save folder page', None),
  (None, 0, 'Taps anywhere else', 'The bubble closes. The tap is not passed to the emulator. The red badge stays', 'd5b'),
  ('?', 'Folder chosen in PixelRelay?', [
   ('yes', 'The red badge goes when the check after the answer finds nothing left to ask. His bubble is the list of saves again', 'd1a'),
   ('no', 'The red badge stays. This bubble is the only one, also with a game running. No games are listed, because none of them is syncing', None)]),
  ('?', 'Sync in the emulator\'s bubble?', [
   ('no', 'Sync is not shown in the emulator\'s bubble that asks for Unlock or Choose', None)])]),
 ('dn5', 'The emulator needs you: the folder cannot be reached', 'disko-rest', '23', [
  ('Choose', 0, 'Taps Choose', 'PixelRelay opens on this emulator\'s save folder page', None),
  (None, 0, 'Taps anywhere else', 'The bubble closes. The tap is not passed to the emulator. The red badge stays', 'd5b'),
  ('?', 'Folder chosen in PixelRelay?', [
   ('yes', 'The red badge goes when the check after the answer finds nothing left to ask. His bubble is the list of saves again', 'd1a'),
   ('no', 'The red badge stays. This bubble is the only one, also with a game running. No games are listed, because none of them is syncing', None)]),
  ('?', 'Is the storage itself there?', [
   ('yes', 'The bubble is as drawn, with Choose', None),
   ('the SD card is out', 'He stays gray and says "Not synced · SD card not found". There is no Choose', None),
   ('locked after a restart', 'He stays gray and says "Not synced · Turn Wi-Fi on once". There is no Choose', None)]),
  ('?', 'Folder reached again by itself?', [
   ('yes', 'The red badge goes when the next check finds the folder. His bubble is the list of saves again', 'd1a'),
   ('no', 'The bubble stays', None)]),
  ('?', 'Sync in the emulator\'s bubble?', [
   ('no', 'Sync is not shown in the emulator\'s bubble that asks for Unlock or Choose', None)])]),
 ('dn6', 'A game: a save held back', 'disko', '6', [
  ('Save · Today, 11:10 AM', 0, 'Taps the tile of the save on this device', 'That save is picked and kept. Nothing is overwritten before the pick, and both saves stay in the game\'s history. The bubble closes. The save goes up, and his badge shows the arrow at once and then the tick', 'd5c'),
  ('Save · 25 Dec, 9:30 PM', 0, 'Taps the tile of the save last synced', 'That save is picked and kept. Both saves stay in the game\'s history. The bubble closes. The emulator closes and opens again, so that the picked save is put in place', None),
  (None, 0, 'Taps anywhere else', 'The bubble closes. Nothing is picked and nothing is overwritten. The red badge stays. Sync is not in this bubble, and a tile has no button', 'd5b'),
  ('?', 'What looks wrong?', [
   ('one of six', 'The top line names it: "Blank save", "Smaller save", "Missing files", "Major change", "Different format" or "Older save". The rest of the bubble is the same', None)]),
  ('?', 'Answered on the app\'s pages?', [
   ('yes, in the bottom card', 'It is answered here too. The red badge goes when the check after the answer finds nothing left to ask', 'dg1'),
   ('no', 'The choice waits, red. The held save is not sent', None)]),
  ('?', 'Game writes a save before the pick?', [
   ('yes', 'Nothing is overwritten. The tile of this device shows the save just written, and the choice waits', None),
   ('no', 'The two tiles stay', None)]),
  ('?', 'Opened from the emulator\'s list?', [
   ('yes', 'The same choice stands under the game\'s card, and the header\'s icon is Back', 'dn11'),
   ('no', 'The bubble is as drawn', None)])]),
 ('dn7', 'A game: checking', 'disko', '7', [
  (None, 0, 'Taps the moving bar', 'Nothing. He is at work already', None),
  (None, 0, 'Taps anywhere else', 'The bubble closes. The tap is not passed to the emulator. The look goes on', 'd5a'),
  (None, 0, 'Taps Disko a second time', 'The bubble closes. A tap anywhere else closes it too', 'd5a'),
  ('?', 'What does the look find?', [
   ('the save is on the server and the newest', 'The line says Synced, with the time. The mark is the tick', 'dg1'),
   ('a save to send', 'The line says "Uploading", and the mark is the arrow', 'dg2'),
   ('a newer save from elsewhere', 'His badge is red, and the bubble asks for Restart', 'dg3'),
   ('two different saves', 'His badge is red, and the bubble asks for a pick', 'dg4'),
   ('a save that looks wrong', 'His badge is red, and the bubble asks for a pick, naming what looks wrong', 'dn6'),
   ('the server is not reached', 'The line is "Not synced · Server not reached"', 'dn8'),
   ('the sync fails', 'The line is "Not synced · Sync failed"', 'dn10'),
   ('no save of this game, here or on the server', 'The line is "No save yet"', 'dn9')]),
  ('?', 'Emulator left?', [
   ('yes', 'With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between. The look goes on', None),
   ('no', 'He stays', None)])]),
 ('dn8', 'A game: not synced, server not reached', 'disko', '8', [
  ('Sync', 0, 'Taps Sync', 'This game is looked at again now', 'dn7'),
  (None, 0, 'Taps anywhere else', 'The bubble closes. The tap is not passed to the emulator. He is gray, with the gray mark while a save waits: nothing is asked of the player', 'd5a'),
  (None, 0, 'Taps Disko a second time', 'The bubble closes. A tap anywhere else closes it too', 'd5a'),
  ('?', 'Server reached again?', [
   ('yes', 'The app tries again by itself. A save that waited goes up, and the line says "Uploading"', 'dg2'),
   ('no', 'The line stays. Disko has the gray mark while a save waits, and rests otherwise. The reason is in the app\'s bottom card', None)]),
  ('?', 'Server reached, but the sync failed?', [
   ('yes', 'The line is "Not synced · Sync failed". The app tries again by itself. Nothing in the bubble is red', 'dn10'),
   ('no', 'The line is as drawn', None)]),
  ('?', 'Emulator writes a save meanwhile?', [
   ('yes', 'The save stays on this device and goes up when the server is reached. Nothing is lost', None),
   ('no', 'Nothing changes', None)]),
  ('?', 'Emulator left?', [
   ('yes', 'With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between. The reason is in the app\'s bottom card', None),
   ('no', 'He stays', None)])]),
 ('dn9', 'A game: no save yet', 'disko', '9', [
  ('Sync', 0, 'Taps Sync', 'Only this game is looked at. The line says "Checking" and the bar moves. With no save found the line is "No save yet" again', None),
  (None, 0, 'Taps anywhere else', 'The bubble closes. The tap is not passed to the emulator. He is at rest again, gray', 'd5a'),
  (None, 0, 'Taps Disko a second time', 'The bubble closes. A tap anywhere else closes it too', 'd5a'),
  ('?', 'Emulator wrote the first save?', [
   ('yes', 'The line says "Save found", and the save goes up', 'dg5'),
   ('no', 'The line stays "No save yet"', None)]),
  ('?', 'Save arrived from another device?', [
   ('yes', 'It is not put in place while the emulator is on the screen. His badge is red, and the bubble asks for Restart', 'dg3'),
   ('no', 'Nothing changes', None)]),
  ('?', 'Game closed, emulator still open?', [
   ('yes', 'No game runs any more, so he speaks of the emulator only. His bubble is the emulator\'s', 'd1a'),
   ('no', 'The bubble stays about this game', None)]),
  ('?', 'Emulator left?', [
   ('yes', 'With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between', None),
   ('no', 'He stays', None)])]),
 ('dn10', 'A game: not synced, sync failed', 'disko', '10', [
  ('Sync', 0, 'Taps Sync', 'This game is looked at again now', 'dn7'),
  (None, 0, 'Taps anywhere else', 'The bubble closes. The tap is not passed to the emulator. He is gray, with the gray mark while a save waits: nothing is asked of the player', 'd5a'),
  (None, 0, 'Taps Disko a second time', 'The bubble closes. A tap anywhere else closes it too', 'd5a'),
  ('?', 'App tried again by itself?', [
   ('yes, and the save goes up', 'The line says "Uploading", and the moving bar stands in the place of Sync', 'dg2'),
   ('yes, and it failed again', 'The line stays. Nothing in the bubble is red', None),
   ('not yet', 'The line stays. Disko has the gray mark while a save waits, and rests otherwise. The reason is in the app\'s bottom card', None)]),
  ('?', 'Server not reached any more?', [
   ('yes', 'The line is "Not synced · Server not reached"', 'dn8'),
   ('no', 'The line is as drawn', None)]),
  ('?', 'Emulator writes a save meanwhile?', [
   ('yes', 'The save stays on this device and goes up when a sync goes through. Nothing is lost', None),
   ('no', 'Nothing changes', None)]),
  ('?', 'Game closed, emulator still open?', [
   ('yes', 'No game runs any more, so he speaks of the emulator only. His bubble is the emulator\'s', 'd1a'),
   ('no', 'The bubble stays about this game', None)]),
  ('?', 'Emulator left?', [
   ('yes', 'With nothing saved he stays five seconds. With a save on its way he stays until its tick was shown. Then he goes. He speaks of nothing else in between. The reason is in the app\'s bottom card', None),
   ('no', 'He stays', None)])]),
 ('dn11', 'Tapping the card that needs you: a save held back', 'disko-rest', '24', [
  ('Save · Today, 11:10 AM', 0, 'Taps the tile of the save on this device', 'That save is picked and kept. Nothing is overwritten before the pick, and both saves stay in the game\'s history. The bubble closes. The save goes up, and his badge shows the arrow at once and then the tick', 'd5c'),
  ('Save · 25 Dec, 9:30 PM', 0, 'Taps the tile of the save last synced', 'That save is picked and kept. Both saves stay in the game\'s history. The bubble closes. The emulator closes and opens again, so that the picked save is put in place', None),
  (None, 0, 'Taps Back, the arrow in the bubble\'s header', 'The list is shown again, with the card on top', 'd1b'),
  (None, 0, 'Taps the card on top', 'Nothing. The choice stands open under it', None),
  (None, 0, 'Taps anywhere else', 'The bubble closes. Nothing is picked and nothing is overwritten. The held save is not sent. The red badge stays', 'd5b'),
  ('?', 'What looks wrong?', [
   ('one of six', 'The card on top names it: "Blank save", "Smaller save", "Missing files", "Major change", "Different format" or "Older save". The rest of the bubble is the same', None)]),
  ('?', 'Answered on the app\'s pages?', [
   ('yes, in the bottom card', 'The card goes when the check after the answer finds nothing left to ask. The newest synced saves are shown', 'd1a'),
   ('no', 'The choice waits, red. The held save is not sent', None)]),
  ('?', 'That game started?', [
   ('yes', 'His bubble is about that game, with the same choice', 'dn6'),
   ('no', 'The choice stays', None)]),
  ('?', 'Sync in the choice?', [
   ('no', 'Sync is not there. The choice is the only thing to press', None)])]),
 ('dg7', 'A game: he cannot tell which', 'disko', '14', [
  (None, 0, 'Taps the card or his line', 'Nothing. There is nothing to press in this bubble', None),
  (None, 0, 'Taps anywhere else', 'The bubble closes. The tap is not passed to the emulator. The gray mark stays', 'd5f'),
  ('?', 'Is the game known now?', [
   ('yes', 'The bubble is the usual one for that game', 'dg1'),
   ('no', 'The bubble stays as it is. No other game is named', None)]),
  ('?', 'Game closed, emulator still open?', [
   ('yes', 'He speaks of the emulator only', 'd1a'),
   ('no', 'The bubble stays', None)])]),
 ('dg8', 'A game: from outside the games folder', 'disko', '15', [
  (None, 0, 'Taps the game or his line', 'Nothing. There is nothing to press in this bubble', None),
  (None, 0, 'Taps anywhere else', 'The bubble closes. The tap is not passed to the emulator. The gray mark stays', 'd5f'),
  ('?', 'Is the game in the games folder now?', [
   ('yes, it was moved, or that folder was picked', 'The game is one of the games here, and the bubble is the usual one', 'dg1'),
   ('no', 'The bubble stays as it is. The folder is not taken', None)]),
  ('?', 'Game closed, emulator still open?', [
   ('yes', 'He speaks of the emulator only', 'd1a'),
   ('no', 'The bubble stays about this game', None)])]),
 ('dr31', 'At the edge: where the strip stands', 'disko-rest', '31', [
  (None, 0, 'Touches the dashed part, or slides a finger in it', 'Disko comes out, and he stays out until the emulator is left', 'd5a'),
  ('The handheld\'s own menu', 0, 'Swipes in from the middle of the edge', 'The handheld\'s own menu opens. The strip is not there', None),
  ('?', 'How does he start next time?', [
   ('"Starts as" is Disko', 'He is beside the game, at rest', 'd5a'),
   ('"Starts as" is Edge strip', 'He is the strip at the edge', 'd6a')]),
  ('?', 'App ended by Android in the game?', [
   ('yes, and started again', 'He is back by himself, where he was put or as he starts, and names the same game', None),
   ('no', 'Nothing changes', None)])]),
 ('dg9', 'A game: not supported', 'disko', '16', [
  (None, 0, 'Taps the game or his line', 'Nothing. There is nothing to press in this bubble', None),
  (None, 0, 'Taps anywhere else', 'The bubble closes. The tap is not passed to the emulator. The gray mark stays', 'd5f'),
  ('?', 'Game closed, emulator still open?', [
   ('yes', 'He speaks of the emulator only', 'd1a'),
   ('no', 'The bubble stays about this game', None)])]),
])
