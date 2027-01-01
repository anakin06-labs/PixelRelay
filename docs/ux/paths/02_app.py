# Flow sheets. Same form as 01_setup.py. A press is (ring text or None, which match, what the player does, what follows, key of next sheet or None).
# What happens without a press is a decision: ('?', 'Short question?', [(answer, what follows, key of next sheet or None)]).
NAME = 'app'
SET = ('The app\'s pages', [
 ('h1', 'Home: grid view', 'home', '1', [
  ('Last played', 0, 'Presses A on Last played', 'That game\'s page opens', 'g1'),
  ('ARMSX2', 0, 'Presses A on an emulator\'s card', 'The emulator opens, on its Played tab, as a list', 'e2'),
  ('Activity', 0, 'Presses RB', 'Activity', 'a1'),
  ('Settings', 0, 'Presses RB twice', 'Settings', 'st1'),
  (None, 0, 'Presses Y, Search, top right', 'Search opens in the place of the tabs. It looks through the games of every emulator', 'h9'),
  (None, 0, 'Presses Select, View, top right', 'The same cards as a carousel. The view the player chose is kept', 'h3'),
  (None, 0, 'Taps Disko, top left', 'Nothing. He cannot be pressed, and the highlight never stands on him', None),
  ('?', 'What does the bottom card show?', [
   ('nothing to say', 'No card. The card never comes up to say that all is synced', None),
   ('two different saves', 'The game and "Two different saves", with the two saves to press. X moves the highlight onto them, and A on one keeps that save', 'g2'),
   ('a save held back', 'The same card with the same two tiles. Its first line is the reason, such as "Smaller save"', 'g3'),
   ('a newer save', 'The game, "Newer save found" and "Closes RetroArch to load it", with Restart', 'p1'),
   ('a newer save, without Unlock', 'So too with Unlock done while the app has no connection to the emulator. The line is "Close RetroArch to load it", and there is nothing to press', 'p2'),
   ('no server', '"Not synced", "Connect your server", with Connect. Connect opens the server step of setup, by itself', None),
   ('everything is paused', '"PixelRelay" and "Paused", with Resume. Every emulator\'s card says "Paused", and none says "Sync off" for it', 'h18'),
   ('emulators locked', 'The emulators, "Not synced", with one Unlock for all of them', 'h2'),
   ('save folder to choose', 'The emulator, "Not synced", with Choose. Choose opens the folder browser at once, for that emulator\'s save folder', 'b1'),
   ('locked after a restart', 'The emulator, "Not synced" and "Turn Wi-Fi on once". Nothing to press', 'p4'),
   ('the SD card is out', 'The emulator, "Not synced" and "SD card not found". Nothing to press', 'p5'),
   ('no games folder', '"Games not found", with Choose. Choose opens the folder browser for the games folder', 'b1'),
   ('background not allowed', '"Sync stops in games", with Allow. Allow opens Android\'s own screen', None),
   ('app stopped when closed', '"Sync stops when closed", with Unlock. Unlock opens the Unlock page', None),
   ('the app itself failed', '"This device", "Sync failed", "Trying again by itself". Nothing to press', None),
   ('server not reached', 'After a short break nothing is said. When it lasts: "Server not reached", "Saves sync when it is back". Nothing to press', None),
   ('a save is moving', 'The game and "Uploading" with its bar. Nothing to press. Once the server has confirmed the save the card says "Synced" for a moment and goes', None),
   ('a newer version', '"PixelRelay" with its version, "Update ready" and the size, with Update', 'h16'),
   ('several at once', 'One card at a time, in the order of this list', None)]),
  ('?', 'Any emulator found?', [
   ('yes', 'One card for each emulator, in the order of the list of supported emulators. Its mark stands with its words. One with no save yet has a gray mark and "No save yet". One that has saves, but was not yet seen to write where they are, or whose folder was chosen by hand, says "Save once in the game"', 'h17'),
   ('no', 'No cards. The bottom card says "No emulators found" and has nothing to press', 'h6')]),
  ('?', 'Any game played yet?', [
   ('yes', 'Last played shows the game, its mark and when it was last played', None),
   ('no', 'There is no "Last played" card. The emulator cards start first', 'h7')]),
  ('?', 'Was an emulator uninstalled?', [
   ('yes', 'Its card stays in its place, gray, with "Not installed" and no tick, until it is hidden', 'h14'),
   ('installed again', 'Its card is as before, hidden or not. The saves it is missing come from the server', None),
   ('no', 'Nothing changes', None)]),
  ('?', 'Is an emulator\'s sync switched off?', [
   ('yes', 'Its card carries a gray pause mark and "Sync off", where it stands. The other cards keep their marks. No bottom card comes up on Home for it', 'h10'),
   ('no', 'Every card carries its usual mark', None)]),
  ('?', 'Is the screen nearly square?', [
   ('yes', 'Three cards stand in a row, and "Last played" is as wide as two of them. The next row is cut off at the edge and scrolls up', 'h8'),
   ('no', 'Four cards stand in a row, and "Last played" is as wide as two of them. Rows that do not fit are cut off at the edge and scroll up', None)])]),
 ('h2', 'Home: emulators are locked', 'home', '2', [
  ('Unlock', 0, 'Presses X, Unlock', 'The Unlock page opens. Unlock is done once, for every locked emulator', None),
  ('ARMSX2', 0, 'Presses A on an emulator\'s card', 'The emulator opens. A locked one has nothing to list and shows the same card', 'e8a'),
  ('Last played', 0, 'Presses A on Last played', 'That game\'s page opens', 'g1'),
  ('Activity', 0, 'Presses RB', 'Activity', 'a1'),
  ('Settings', 0, 'Presses RB twice', 'Settings', 'st1'),
  (None, 0, 'Presses Select, View, top right', 'The same cards as a carousel', 'h3'),
  ('?', 'Are the emulators unlocked?', [
   ('yes', 'The locks and the card are gone. No card changes its place', 'h1'),
   ('no', 'The page stays as it is', None)])]),
 ('h3', 'Home: carousel view, as Home opens', 'home', '3', [
  (None, 0, 'Presses left or right', 'The cards move by one. The dots show the place. The first stop is Last played, then the emulators', None),
  ('The Legend of Zelda: The Minish Cap', 0, 'Presses A on Last played', 'That game\'s page opens', 'g1'),
  ('RetroArch', 0, 'Presses right, or taps the card at the side', 'The card at the side comes to the middle and is the large one', 'h12'),
  ('Activity', 0, 'Presses RB', 'Activity', 'a1'),
  ('Settings', 0, 'Presses RB twice', 'Settings', 'st1'),
  (None, 0, 'Presses Y, Search, top right', 'Search opens in the place of the tabs. It looks through the games of every emulator', 'h9'),
  (None, 0, 'Presses Select, View, top right', 'The cards as a grid. The view the player chose is kept', 'h1'),
  ('?', 'Which view does Home open with?', [
   ('none chosen yet', 'The carousel', None),
   ('the player chose the grid', 'The grid', 'h1')]),
  ('?', 'Anything for the bottom card?', [
   ('yes', 'The same card as in the grid view', 'h1'),
   ('no', 'No card', None)])]),
 ('h6', 'Home: no emulator found', 'home', '6', [
  ('Activity', 0, 'Presses RB', 'Activity', 'a1'),
  ('Settings', 0, 'Presses RB twice', 'Settings. "Emulators" says "No emulators found"', 'st1'),
  (None, 0, 'Presses Y, Search, top right', 'Search opens in the place of the tabs. With no game on this device it finds nothing', 'h9'),
  (None, 0, 'Presses Select, View, top right', 'The view changes, and the view the player chose is kept. With no cards the page looks the same', None),
  (None, 0, 'Presses A', 'Nothing. No card is there to press, and there is no highlight', None),
  (None, 0, 'Presses X', 'Nothing. The bottom card has nothing to press', None),
  (None, 0, 'Taps Disko, top left', 'Nothing. He cannot be pressed, and the highlight never stands on him', None),
  ('?', 'Is an emulator found now?', [
   ('yes', 'One card for it, in the order of the list of supported emulators. The card "No emulators found" goes. It carries the gray mark until its first save', 'h7'),
   ('no', 'The page stays as it is: no cards, and the bottom card with "No emulators found"', None)]),
  ('?', 'Does another matter need the card?', [
   ('yes, with a button', 'That card comes first: Connect, Choose or Allow. "No emulators found" comes after it', 'h1'),
   ('no', 'The card shows "This device" and "No emulators found". Nothing to press', None)])]),
 ('h7', 'Home: before any game was played', 'home', '7', [
  ('RetroArch', 0, 'Presses A on an emulator\'s card', 'The emulator opens, on its Played tab. With nothing played, "Played" shows the one line "No games played"', 'e2'),
  ('Activity', 0, 'Presses RB', 'Activity', 'a1'),
  ('Settings', 0, 'Presses RB twice', 'Settings', 'st1'),
  (None, 0, 'Presses Y, Search, top right', 'Search opens in the place of the tabs. It looks through the games of every emulator', 'h9'),
  (None, 0, 'Presses Select, View, top right', 'The same cards as a carousel. With no "Last played" card, the first stop is the first emulator', 'h3'),
  (None, 0, 'Taps Disko, top left', 'Nothing. He cannot be pressed, and the highlight never stands on him', None),
  ('?', 'Is a game played now?', [
   ('yes', 'The "Last played" card stands first, with the game, its mark and when it was last played', 'h1'),
   ('no', 'There is no "Last played" card. The emulator cards start first', None)]),
  ('?', 'Has an emulator saved yet?', [
   ('yes', 'Its card carries the tick once the save is synced', None),
   ('no', 'Its card carries the gray mark. Nothing is asked', None)]),
  ('?', 'Anything for the bottom card?', [
   ('yes', 'The same card as on Home with games played', 'h1'),
   ('no', 'No card', None)])]),
 ('h8', 'Home: the nearly square screen', 'home', '8', [
  ('Last played', 0, 'Presses A on Last played', 'That game\'s page opens', 'g1'),
  ('ARMSX2', 0, 'Presses A on an emulator\'s card', 'The emulator opens, on its Played tab, as a list', 'e2'),
  ('Activity', 0, 'Presses RB', 'Activity', 'a1'),
  ('Settings', 0, 'Presses RB twice', 'Settings', 'st1'),
  (None, 0, 'Presses Y, Search, top right', 'Search opens in the place of the tabs', 'h9'),
  (None, 0, 'Presses Select, View, top right', 'The same cards as a carousel. The view the player chose is kept', 'h3'),
  (None, 0, 'Moves the highlight down, onto the row cut off at the edge', 'The cards scroll up, below the bar, and the highlight glides, as one movement', None),
  (None, 0, 'Taps Disko, top left', 'Nothing. He cannot be pressed, and the highlight never stands on him', None),
  ('?', 'Do the cards fit the screen?', [
   ('yes', 'Nothing scrolls', None),
   ('no', 'Three cards stand in a row, and "Last played" is as wide as two of them. The next row is cut off at the edge, which shows that there is more', None)]),
  ('?', 'Anything for the bottom card?', [
   ('yes', 'The same card as on the wide screen. The cards pass under it', 'h1'),
   ('no', 'No card', None)])]),
 ('h9', 'Home: Search open', 'home', '9', [
  (None, 0, 'Types a name in the field', 'The results stand under the field as game cards, grouped under each emulator\'s name, with played games first in each group', None),
  ('The Legend of Zelda: The Minish Cap', 0, 'Presses A on a result', 'That game\'s page opens, in that emulator', 'g1'),
  ('The Legend of Zelda: Oracle of Ages', 0, 'Presses A on a result that is only on the server', 'Its emulator opens under "On server", with the highlight on that game', 'e3'),
  (None, 0, 'Presses A on a result under another emulator', 'That game\'s page opens, in that emulator', 'g1'),
  (None, 0, 'Presses B, or taps the cross at the end of the field', 'One press closes the keyboard and Search. The tabs are back', 'h1'),
  (None, 0, 'Presses LB or RB', 'Nothing. The tabs are not there while Search is open. B closes Search first', None),
  (None, 0, 'Presses Y or Select', 'Nothing. Search is open already, and the results have one view', None),
  ('?', 'Anything typed?', [
   ('no', 'The place of the results shows "Results appear here, played games first"', None),
   ('yes, with results', 'Game cards under each emulator\'s name. The names stand in the order of Home\'s cards. An emulator with no result is not named', None),
   ('yes, no results', 'The place of the results shows "No results"', None),
   ('yes, still reading', 'The place of the results shows "Reading your games" with the moving bar. "No results" is said only once the games have been read', None)]),
  ('?', 'Is the game on this device?', [
   ('yes', 'It is found. The result is the game\'s card as in its emulator\'s grid', None),
   ('only on the server', 'It is found too, with its dimmed cover. A on it opens its emulator under "On server", with the highlight on it, where it is downloaded', 'e3'),
   ('here, missing on the server', 'Its card is grayed, with the badge "Missing on server". The highlight passes over it, and a tap on it does nothing', None)]),
  ('?', 'Anything for the bottom card?', [
   ('yes', 'It comes up as on every page. X presses its button', None),
   ('no', 'No card', None)])]),
 ('h10', 'Home: an emulator with sync off', 'home', '10', [
  ('PPSSPP', 0, 'Presses A on the card with the pause mark', 'The emulator opens, on its Played tab. Its games carry no mark. The bottom card says "Sync off" and has "Turn on"', 'e10'),
  ('ARMSX2', 0, 'Presses A on another emulator\'s card', 'The emulator opens, on its Played tab, as a list', 'e2'),
  ('Last played', 0, 'Presses A on Last played', 'That game\'s page opens', 'g1'),
  ('Activity', 0, 'Presses RB', 'Activity. It has a row "Sync off" for that emulator', 'a5'),
  ('Settings', 0, 'Presses RB twice', 'Settings', 'st1'),
  (None, 0, 'Presses Y, Search, top right', 'Search opens in the place of the tabs', 'h9'),
  (None, 0, 'Presses Select, View, top right', 'The same cards as a carousel. The card keeps its pause mark', 'h3'),
  (None, 0, 'Presses X', 'Nothing. No bottom card comes up on Home for an emulator whose sync is switched off', None),
  ('?', 'Is its sync turned on again?', [
   ('yes', 'The pause mark goes. The card carries its usual mark, where it stands', 'h1'),
   ('no', 'The card keeps the gray pause mark. No card changes its place', None)]),
  ('?', 'Was the last game played in it?', [
   ('yes', 'The "Last played" card carries no mark', None),
   ('no', 'The "Last played" card carries its usual mark', None)]),
  ('?', 'Anything for the bottom card?', [
   ('yes', 'A card for another emulator or another matter comes up as usual', 'h1'),
   ('no', 'No card', None)])]),
 ('e1', 'An emulator: grid view', 'emulator', '1', [
  (None, 0, 'Presses B, Back', 'Home. The emulator closes back to its card', 'h1'),
  ('Armored Core 3', 0, 'Presses A on a game\'s card', 'That game\'s page opens', 'g1'),
  ('On device', 0, 'Presses RB', 'The games on this device that this emulator opens', 'e4'),
  ('On server', 0, 'Presses RB twice', 'The games the server has for this emulator that are not on this device', 'e3'),
  (None, 0, 'Presses Y, Search, top right', 'Search takes the place of the tabs', 'e7'),
  (None, 0, 'Presses Select, View, top right', 'The same games as a list. The view the player chose is kept. It is one choice for all emulators', 'e2'),
  (None, 0, 'Presses Start, or the gear, top right', 'The emulator\'s settings open', 'es1'),
  ('?', 'Any game played here?', [
   ('yes', 'One card for each game played, the game played last first', None),
   ('no', 'The one line "No games played"', None),
   ('not known yet', '"Reading your games" with the moving bar, after a quarter of a second', 'e15')]),
  ('?', 'Is the emulator ready?', [
   ('yes', 'No card for the emulator. The gear is plain', None),
   ('locked', 'Nothing to list. The bottom card comes up with Unlock. The gear carries a red dot', 'e8a'),
   ('folder to choose', 'Nothing to list. The bottom card comes up with "Not synced" and "Choose its save folder", with Choose. The gear carries a red dot', 'e8a'),
   ('sync switched off', 'The games are listed as usual and carry no mark. The bottom card shows the emulator and "Saves stay on this device", the gray pause mark, then "Sync off" and "Turn on to sync its saves", with "Turn on". The gear carries no dot', 'e10')]),
  ('?', 'A save moves, or the server is out?', [
   ('yes', 'The bottom card comes up on this page, for this emulator and its games', None),
   ('no', 'No card. A synced game shows its tick on its own card', None)])]),
 ('e2', 'An emulator: list view, as it opens', 'emulator', '2', [
  (None, 0, 'Presses B, Back', 'Home', 'h1'),
  ('Burnout Revenge', 0, 'Moves the highlight onto another game', 'The right side keeps what it shows until that game is ready. Then its cover, details and saves fade over in place, with the saves at the top. "Delete" and the saves stay in the same place', None),
  (None, 0, 'Holds the D-pad down', 'The highlight runs through the list. Only the game it stops on is loaded on the right', None),
  ('Delete', 0, 'Presses right, then A on Delete', 'Right moves the highlight from the game to its details. A on a game moves it there too. A on "Delete" brings up the warning', 'e5'),
  ('Also in NetherSX2', 0, 'Presses right, then A on Also in', 'The other emulator\'s list opens, with the same game in its middle, the highlight on it and its details beside it. B leads back. With two or more others it is the next one', 'e18'),
  ('Restore', 0, 'Presses right, then A on Restore on a save', 'That save is restored. The save it replaces is kept first. The highlight stays on it, and a second A does nothing. Left moves the highlight back to the game', None),
  ('On device', 0, 'Presses RB', 'The games on this device', 'e4'),
  ('On server', 0, 'Presses RB twice', 'The games on the server only', 'e3'),
  (None, 0, 'Presses Y, Search, top right', 'Search takes the place of the tabs', 'e7'),
  (None, 0, 'Presses Select, View, top right', 'The same games as a grid. The view the player chose is kept. It is one choice for all emulators', 'e1'),
  (None, 0, 'Presses Start, or the gear, top right', 'The emulator\'s settings open', 'es1'),
  ('?', 'Which view does an emulator open with?', [
   ('none chosen yet', 'The list', None),
   ('the player chose the grid', 'The grid, for every emulator', 'e1')]),
  ('?', 'Do the rows fit the screen?', [
   ('yes', 'Nothing scrolls', None),
   ('no', 'The list of games and the saves scroll apart. Each scrolls only while the highlight is in it. The game\'s details stay', None)])]),
 ('e3', 'An emulator: On server', 'emulator', '3', [
  (None, 0, 'Presses B, Back', 'Home', 'h1'),
  ('God of War', 0, 'Presses A on a game', 'The highlight moves to the game\'s details. In the list view no game is ticked', None),
  ('Download', 0, 'Presses A on Download, in the details', 'That one game is downloaded. "Download" goes from its details, and the highlight stands on its row again. The bottom card shows the game, how far the queue is and the bar, with Cancel', 'e11'),
  (None, 0, 'Presses X, Cancel, on the bottom card, while a download runs', 'The game that is downloading is canceled. The next one waiting begins by itself. No other Cancel is on the page', None),
  ('Played', 0, 'Presses LB twice', 'The games played', 'e1'),
  ('On device', 0, 'Presses LB', 'The games on this device', 'e4'),
  (None, 0, 'Presses Y, Search, top right', 'Search takes the place of the tabs', 'e7'),
  (None, 0, 'Presses Select, View, top right', 'The same games as a grid, each with a box to tick', 'e6'),
  (None, 0, 'Presses Start, or the gear, top right', 'The emulator\'s settings open', 'es1'),
  ('?', 'Is the server reached?', [
   ('yes', 'The games are listed, grayed. The room left on the device stands beside "Download" in the details', None),
   ('yes, and it has no other game', 'The one line "No games found"', None),
   ('no', 'The tab lists the games it knew last. The bottom card says "Server not reached"', None),
   ('no, and no list is known', 'The one line "Server not reached", never "No games found"', 'e16')]),
  ('?', 'Download finished?', [
   ('yes', 'The game leaves "On server" and stands under "On device". Activity has a row "Game downloaded"', None),
   ('still running', 'The card says how far the queue is, with the bar and Cancel. The game stays under "On server". The line under its name shows a bar in the place of its size, and a game waiting shows "Waiting" there. Its details have no "Download"', 'e11'),
   ('failed', 'The bottom card shows the game, "Not downloaded" and the one reason, with Retry. Activity has a row "Not downloaded" with the same reason', 'g8a')])]),
 ('e4', 'An emulator: a game missing on the server', 'emulator', '4', [
  (None, 0, 'Presses B, Back', 'Home', 'h1'),
  ('Okami', 0, 'Moves the highlight toward the grayed game, or taps it', 'Nothing. The highlight passes over it, and a tap on it does nothing. It has no page, no saves listed and no "Delete"', None),
  ('Armored Core 3', 0, 'Presses A on another game\'s card', 'That game\'s page opens', 'g1'),
  ('Played', 0, 'Presses LB', 'The games played', 'e1'),
  ('On server', 0, 'Presses RB', 'The games on the server only', 'e3'),
  (None, 0, 'Presses Select, View, top right', 'The same games as a list', 'e2'),
  (None, 0, 'Presses Start, or the gear, top right', 'The emulator\'s settings open', 'es1'),
  ('?', 'Does the server have the game now?', [
   ('yes', 'The badge goes. The game is like any other', None),
   ('no', 'The game stays grayed with its badge, in its place in the order. Nothing of it is synced', None)]),
  ('?', 'Any game on this device?', [
   ('yes', 'One card for each game', None),
   ('no', 'The one line "No games found"', None),
   ('not known yet', '"Reading your games" with the moving bar', 'e15')])]),
 ('e5', 'An emulator: Delete and its warning', 'emulator', '5', [
  ('Cancel', 0, 'Presses A on Cancel, or B', 'The warning closes. Nothing is deleted. Cancel is highlighted first', 'e2'),
  ('Delete', 1, 'Moves to Delete and presses A', 'The game is deleted from storage. Its save stays, and nothing on the server is touched. The game is under "On server" again, and no longer under "Played" or "On device"', 'e3'),
  ('?', 'Does the server hold the same game?', [
   ('yes', 'The game is deleted. Activity has a row "Game deleted"', 'e3'),
   ('no, or it cannot be asked', 'The game stays. The bottom card shows the game, "Not deleted" and the one reason, such as "The server does not have this game". Nothing to press. The card goes with the next press', 'g8c')])]),
 ('e6', 'An emulator: On server, several ticked', 'emulator', '6', [
  (None, 0, 'Presses B, Back', 'Home', 'h1'),
  ('Advance Wars 2', 0, 'Presses A on a game', 'Its tick is set or taken away. The card adds up the count and the size', None),
  ('Download', 0, 'Presses X, Download', 'The ticked games are downloaded. The bottom card shows the game that is downloading, how far the queue is, such as "Downloading 2 of 3", and the bar, with Cancel', 'e9'),
  (None, 0, 'Presses X, Cancel, on the bottom card, while a download runs', 'The game that is downloading is canceled. The next one waiting begins by itself. No other Cancel is on the page', None),
  ('C', 0, 'Presses right, onto the letters, and chooses one', 'The first game of that letter comes to the top, with the highlight on it. A letter without a game is dimmed and passed over', None),
  ('Played', 0, 'Presses LB twice', 'The games played. The ticks and their card are gone', 'e1'),
  ('On device', 0, 'Presses LB', 'The games on this device. The ticks and their card are gone', 'e4'),
  (None, 0, 'Presses Y, Search, top right', 'Search takes the place of the tabs. The ticks and their card are gone', 'e7'),
  (None, 0, 'Presses Select, View, top right', 'The same games as a list, with nothing ticked', 'e3'),
  (None, 0, 'Presses Start, or the gear, top right', 'The emulator\'s settings open', 'es1'),
  ('?', 'Any game ticked?', [
   ('yes', 'The bottom card shows the count, the size and the room left, then "Ready to download" and where they go, with Download', None),
   ('no', 'No card', None)]),
  ('?', 'Download finished?', [
   ('yes', 'Each game leaves "On server" when its download ends and stands under "On device". Activity has a row for each', None),
   ('still running', 'The card says how far the queue is, with the bar and Cancel. The game that is downloading shows a bar in the place of its size, and a game waiting shows "Waiting" there. Neither has a box to tick', 'e9'),
   ('failed', 'The bottom card shows the game, "Not downloaded" and the one reason, such as "Not enough storage", with Retry. Activity has a row "Not downloaded" with the same reason', 'g8a')])]),
 ('e7', 'An emulator: Search open', 'emulator', '7', [
  (None, 0, 'Presses B, or taps the cross at the end of the field', 'One press closes the keyboard and Search. The tabs are back', 'e6'),
  ('zelda', 0, 'Types a name', 'The results take the place of the line', None),
  ('?', 'Anything typed?', [
   ('no', 'The line "Results appear here, played games first"', None),
   ('yes, with results', 'The games found among this emulator\'s games on all three tabs, played games first', None),
   ('yes, no results', 'The line "No results"', None),
   ('yes, still reading', '"Reading your games" with the moving bar', None)]),
  ('?', 'A result is pressed?', [
   ('yes', 'The result acts as it does on its tab. A game under "Played" or "On device" opens its page', 'g1'),
   ('no', 'The page stays as it is', None)])]),
 ('e8a', 'An emulator: not ready', 'emulator', '8a', [
  ('Unlock', 0, 'Presses X, Unlock', 'The Unlock page opens. Unlock is done once and opens every locked emulator together', None),
  (None, 0, 'Presses B, Back', 'Home. The emulator\'s card carries the lock', 'h2'),
  (None, 0, 'Presses Start, or the gear with its dot, top right', 'The emulator\'s settings open. The row that is the cause has the same button', 'es6'),
  ('On device', 0, 'Presses RB', 'The On device tab. The card stays', None),
  ('On server', 0, 'Presses RB twice', 'The On server tab. The card stays', None),
  ('?', 'Why is the emulator not ready?', [
   ('locked by Android', 'The emulator, "Saves locked by Android" and the red lock, then "Not synced" and "Unlock to sync its saves", with Unlock', None),
   ('found in 2 folders', 'The emulator, "Saves found in 2 folders" and the red mark, then "Not synced" and "Choose its save folder", with Choose', None),
   ('folder not reached', 'Its storage is there. The emulator, "Saves cannot be reached" and the red mark, then "Not synced" and "Choose its save folder", with Choose', None),
   ('after a restart, no Wi-Fi yet', 'The gray hourglass and "Turn Wi-Fi on once", without Choose', 'p4'),
   ('the SD card is out', 'The gray hourglass and "SD card not found", without Choose', 'p5'),
   ('no new saves', 'The emulator, "No new saves here" and the red mark, then "Not synced" and "Choose its save folder", with Choose. It comes after five openings, at least twelve hours apart', None)]),
  ('?', 'Is Choose pressed?', [
   ('yes', 'The folder browser opens at once, for this emulator\'s save folder', 'b1'),
   ('no', 'The card stays', None)]),
  ('?', 'Is it settled?', [
   ('yes', 'The card and the gear\'s dot are gone', 'e1'),
   ('no', 'The page stays as it is', None)])]),
 ('e9', 'An emulator: On server, downloads running', 'emulator', '9', [
  ('Cancel', 0, 'Presses X, Cancel', 'The game that is downloading is canceled. It has its size and its box to tick again. The next one waiting begins by itself. No other Cancel is on the page', None),
  ('Astro Boy', 0, 'Presses A on the game that is downloading', 'Nothing. It has no box to tick', None),
  ('Banjo Pilot', 0, 'Presses A on a game that waits', 'Nothing. It has no box to tick', None),
  ('Aladdin', 0, 'Presses A on another game', 'Its tick is set or taken away. The other games keep their boxes while a download runs. With a game ticked, the card of the ticked games comes first, with Download', 'e6'),
  (None, 0, 'Presses B, Back', 'Home. The download goes on, and the same card is up there', 'h1'),
  ('Played', 0, 'Presses LB twice', 'The games played. The card stays', 'e1'),
  ('On device', 0, 'Presses LB', 'The games on this device. The card stays', 'e4'),
  ('C', 0, 'Presses right, onto the letters, and chooses one', 'The first game of that letter comes to the top, with the highlight on it. A letter without a game is dimmed and passed over', None),
  (None, 0, 'Presses Y, Search, top right', 'Search takes the place of the tabs', 'e7'),
  (None, 0, 'Presses Select, View, top right', 'The same games as a list. The line under a game\'s name shows the bar or "Waiting", and its details have no "Download"', 'e11'),
  (None, 0, 'Presses Start, or the gear, top right', 'The emulator\'s settings open', 'es1'),
  ('?', 'How does the download end?', [
   ('finished, others wait', 'The game leaves "On server" and stands under "On device". The next one waiting begins by itself, and the card shows it. Activity has a row "Game downloaded"', None),
   ('finished, it was the last', 'The game leaves "On server" and stands under "On device". The card goes. Activity has a row "Game downloaded"', 'e6'),
   ('failed', 'The bottom card shows the game, "Not downloaded" and the one reason, with Retry. The game has its size and its box again. The next one waiting begins by itself. Activity has a row "Not downloaded"', 'g8a')]),
  ('?', 'Is Download pressed for more games?', [
   ('yes', 'They wait in the queue, each with "Waiting" in the place of its size. The card counts them in', None),
   ('no', 'The queue stays as it is', None)])]),
 ('e10', 'An emulator: sync switched off', 'emulator', '10', [
  ('Turn on', 0, 'Presses X, Turn on', 'The emulator\'s sync is switched on again. The card goes, and the games carry their marks again. Activity has a row "Sync on"', 'e1'),
  (None, 0, 'Presses B, Back', 'Home. The emulator\'s card carries the gray pause mark', 'h10'),
  ('Armored Core 3', 0, 'Presses A on a game\'s card', 'That game\'s page opens. The game carries no mark there', 'g1'),
  ('On device', 0, 'Presses RB', 'The games on this device, without marks. The card stays', None),
  ('On server', 0, 'Presses RB twice', 'The games on the server only. They are downloaded as usual', 'e3'),
  (None, 0, 'Presses Y, Search, top right', 'Search takes the place of the tabs', 'e7'),
  (None, 0, 'Presses Select, View, top right', 'The same games as a list, without marks', 'e2'),
  (None, 0, 'Presses Start, or the gear, top right', 'The emulator\'s settings open. "Sync" is off there. The gear carries no dot', 'es1'),
  ('?', 'Is the sync on again?', [
   ('yes', 'The card goes. The games carry their marks again', 'e1'),
   ('no', 'The card "Sync off" stays up for as long as the sync is off and no other card applies', None)]),
  ('?', 'Does another card apply?', [
   ('yes', 'That card comes first. "Sync off" is the last in the order', None),
   ('no', 'The card shows the emulator and "Saves stay on this device", the gray pause mark, then "Sync off" and "Turn on to sync its saves"', None)]),
  ('?', 'Locked, or a folder to choose?', [
   ('yes', 'While the sync is off no card comes up for it, and the gear carries no dot. It comes up once the sync is on again', None),
   ('no', 'Nothing more is shown', None)])]),
 ('e11', 'An emulator: On server, list view, downloads running', 'emulator', '11', [
  ('Cancel', 0, 'Presses X, Cancel', 'The game that is downloading is canceled. Its row has its size again, and its details have "Download" again. The next one waiting begins by itself. No other Cancel is on the page', None),
  ('Astro Boy', 0, 'Presses A on the game that is downloading', 'Nothing. Its details have no "Download" and hold nothing to press', None),
  ('Banjo Pilot', 0, 'Moves the highlight onto a game that waits', 'The right side shows that game\'s cover and details, without "Download". A does nothing', None),
  ('C', 0, 'Presses right, from a game without "Download" or from the details, onto the letters, and chooses one', 'The first game of that letter comes to the top, with the highlight on it', None),
  ('Aladdin', 0, 'Moves the highlight onto another game', 'The right side shows that game\'s cover and details, with "Download". A or right moves the highlight to its details', 'e3'),
  (None, 0, 'Presses A on Download, in another game\'s details', 'That game waits in the queue. Its row says "Waiting" in the place of its size, "Download" goes from its details, and the card counts it in', None),
  (None, 0, 'Presses B, Back', 'Home. The download goes on, and the same card is up there', 'h1'),
  ('Played', 0, 'Presses LB twice', 'The games played. The card stays', 'e1'),
  ('On device', 0, 'Presses LB', 'The games on this device. The card stays', 'e4'),
  (None, 0, 'Presses Y, Search, top right', 'Search takes the place of the tabs', 'e7'),
  (None, 0, 'Presses Select, View, top right', 'The same games as a grid. The game that is downloading and the games that wait have no box to tick', 'e9'),
  (None, 0, 'Presses Start, or the gear, top right', 'The emulator\'s settings open', 'es1'),
  ('?', 'How does the download end?', [
   ('finished, others wait', 'The game leaves "On server" and stands under "On device". The next one waiting begins by itself, and the card shows it. Activity has a row "Game downloaded"', None),
   ('finished, it was the last', 'The game leaves "On server" and stands under "On device". The card goes. Activity has a row "Game downloaded"', 'e3'),
   ('failed', 'The bottom card shows the game, "Not downloaded" and the one reason, with Retry. The row has its size again, and the details have "Download" again. The next one waiting begins by itself. Activity has a row "Not downloaded"', 'g8a')]),
  ('?', 'Do the rows fit the screen?', [
   ('yes', 'Nothing scrolls', None),
   ('no', 'The list of games and the saves scroll apart. Each scrolls only while the highlight is in it. The game\'s details stay', None)])]),
 ('g1', 'A game: its page', 'game', '1', [
  ('ARMSX2', 0, 'Presses B, Back', 'The emulator as it was left', 'e1'),
  ('?', 'Was it opened from elsewhere?', [('no, from its emulator', 'Back carries the emulator\'s icon and name', None), ('yes, from Home, Activity or a notification', 'Back has no name, and the emulator\'s icon and name stand at the right', 'g13')]),
  ('Delete', 0, 'Presses A on Delete', 'The warning comes up, over the page', 'e5'),
  ('Also in NetherSX2', 0, 'Presses A on Also in', 'The same game\'s page in the other emulator. B leads back. With two or more others it is the next one, whose own line leads on', 'g1'),
  ('Restore', 0, 'Presses A on a save that shows Restore', 'That save is restored. It does not ask first. The save it replaces is kept first and can be restored in turn. The row shows a bar, then "Restored". The highlight stays on it, and a second A does nothing', None),
  ('In use', 0, 'Presses A on the save in use', 'Nothing', None),
  ('Save state', 0, 'Presses A on a save state', 'Nothing. A save state\'s row holds nothing on its right side', None),
  (None, 0, 'Presses LB, RB, Y, Select or Start', 'Nothing. This page has no tabs, no Search, no View and no gear', None),
  ('?', 'Game still open at Restore?', [
   ('yes', 'The restore cannot start. The bottom card says so', 'g6a'),
   ('no', 'The restore runs. The row shows a bar, then "Restored". "Restored" stays on the row until the page is left', None)]),
  ('?', 'Did the restore work?', [
   ('yes', 'The row says "Restored". Activity has a row "Restored"', None),
   ('no', 'The bottom card shows the game, "Not restored" and the one reason, such as "Save folder not reached". Nothing to press. The row shows "Restore" again and never "Restored"', 'g8b')]),
  ('?', 'What stops the page?', [
   ('nothing', 'No bottom card', None),
   ('two different saves', 'The bottom card comes up with the two saves to press', 'g2'),
   ('a save looks wrong', 'The save is held back. The card has the same two tiles', 'g3'),
   ('server not reached', 'The card says "Server not reached"', 'g6b'),
   ('sync failed', 'The card says "Sync failed"', 'g6c'),
   ('several at once', 'One card at a time, the most pressing first, kept to this game and its emulator', None)]),
  ('?', 'Any save or save state yet?', [
   ('yes', 'One list, the newest first. Only the list scrolls', None),
   ('no', 'The place of the saves shows the one line "No saves yet". The game carries the gray mark and "No save yet"', 'g7'),
   ('not known yet', 'The place of the saves shows "Reading the saves" with the moving bar', 'g11'),
   ('none here, server away', 'The place of the saves shows "Server not reached", never "No saves yet"', None)])]),
 ('g2', 'A game: two different saves', 'game', '2', [
  ('Save · Today, 11:10 AM', 0, 'Presses the first save on the card', 'That save is kept. Both saves stay in the list. The card is gone', 'g1'),
  ('Save · Today, 11:02 AM', 0, 'Presses the second save on the card', 'That save is kept. Both saves stay in the list. The card is gone', 'g1'),
  (None, 0, 'Presses X', 'The highlight moves onto the two saves of the card', None),
  (None, 0, 'Presses A on one of the two top rows', 'Nothing. The two rows hold nothing on their right side. The choice is made on the bottom card', None),
  ('Delete', 0, 'Presses A on Delete', 'The warning comes up', 'e5'),
  ('RetroArch', 0, 'Presses B, Back', 'Back one level, to the emulator. The choice still waits, and the bottom card shows it there and on Home', 'e1'),
  ('?', 'Is a save picked?', [
   ('yes', 'The game\'s mark is the arrow at once, then the tick, with "Synced"', 'g1'),
   ('no', 'The card stays. The game\'s mark is red, with "Not synced"', None)])]),
 ('g3', 'A game: a save held back', 'game', '3', [
  ('Save · Today, 11:10 AM', 0, 'Presses the first tile, the save of this device', 'That save is kept. The card is gone', 'g1'),
  ('Save · 25 Dec', 0, 'Presses the second tile, the save last synced', 'The save last synced is kept. The card is gone', 'g1'),
  (None, 0, 'Presses X', 'The highlight moves onto the two tiles', None),
  ('?', 'Why is the save held back?', [
   ('it is blank', 'The first line says "Blank save"', None),
   ('it is smaller', 'The first line says "Smaller save"', None),
   ('files are missing', 'The first line says "Missing files"', None),
   ('it changed a lot', 'The first line says "Major change"', None),
   ('another format', 'The first line says "Different format"', None),
   ('it is older', 'The first line says "Older save"', None)]),
  ('?', 'Is a save picked?', [
   ('yes', 'The card is gone', 'g1'),
   ('no', 'The save stays held back. The card stays', None)])]),
 ('g4', 'A game: several discs', 'game', '4', [
  (None, 0, 'Presses X, Cancel, on the bottom card', 'The download stops. The card is gone. "Download" stands beside "Delete" again. No other Cancel is on the page', 'g9'),
  ('RetroArch', 0, 'Presses B, Back', 'Back one level', 'e1'),
  ('In use', 0, 'Presses A on the save in use', 'Nothing', None),
  ('?', 'Are all discs here?', [
   ('yes', 'The page is like any other game\'s', 'g1'),
   ('no', 'The line with the size says how many are here, such as "1 of 2 discs". The top part offers "Download" beside "Delete". Before the download no bottom card is up', 'g9')]),
  ('?', 'Is Download pressed?', [
   ('yes', 'The bottom card shows the game, the disc and its size, then "Downloading" with a bar, and Cancel. "Download" is not shown while it runs. "Delete" keeps its place. The mark is the arrow down', None),
   ('no', 'The page stays as it is', None)]),
  ('?', 'Download finished?', [
   ('yes', 'The card is gone. With all discs here, the page is like any other game\'s', 'g1'),
   ('still running', 'The card shows the bar. To press: Cancel, with X', None),
   ('failed', 'The card shows the game, "Not downloaded" and the one reason, such as "Not enough storage", with Retry', 'g8a')])]),
 ('g6a', 'A game: the game is still open', 'game', '6a', [
  ('?', 'Is the game closed?', [
   ('yes', 'The card goes. The restore does not start by itself. The row shows "Restore", and the player presses it again', 'g1'),
   ('no', 'The card stays: "Game still open", "Close it to restore". Nothing to press', None)])]),
 ('g6b', 'A game: the server is not reached', 'game', '6b', [
  ('?', 'Is the server back?', [
   ('yes', 'The saves sync. The card is gone', 'g1'),
   ('no', 'The card stays: "Server not reached", "Saves sync when it is back". Nothing to press', None)])]),
 ('g6c', 'A game: a sync failed', 'game', '6c', [
  ('?', 'Did the next try go through?', [
   ('yes', 'The save is synced. The card is gone', 'g1'),
   ('no', 'The card stays: "Sync failed", "Trying again by itself". Nothing to press', None)])]),
 ('g7', 'A game: no save yet', 'game', '7', [
  ('melonDS', 0, 'Presses B, Back', 'Back one level, to the emulator as it was left', 'e1'),
  ('Delete', 0, 'Presses A on Delete', 'The warning comes up, over the page', 'e5'),
  ('No saves yet', 0, 'Moves the highlight toward the line', 'Nothing. The line cannot be pressed. The highlight stays on "Delete"', None),
  (None, 0, 'Presses LB, RB, Y, Select or Start', 'Nothing. This page has no tabs, no Search, no View and no gear', None),
  ('?', 'Is a first save made?', [
   ('yes', 'When the page is opened again, the save is in the list, and the mark is the tick with "Synced" and the time', 'g1'),
   ('no', 'The place of the saves shows the one line "No saves yet". The game carries the gray mark and "No save yet"', None),
   ('its saves cannot be synced', 'The game says "Not supported", and its saves stay on this device', 'g12')]),
  ('?', 'Saved in another emulator?', [
   ('yes', 'A line "Also in" with that emulator\'s name stands above "Delete". A on it opens the same game\'s page in that emulator', 'g1'),
   ('no', 'No such line', None)]),
  ('?', 'Anything for the bottom card?', [
   ('yes', 'It comes up as on any game\'s page', 'g1'),
   ('no', 'No card', None)])]),
 ('g8a', 'A game: a download failed', 'game', '8a', [
  ('Retry', 0, 'Presses X, Retry', 'The download starts again. The card shows the bar and Cancel', 'e9'),
  (None, 0, 'Presses B, Back', 'Back one level. The card stays up', None),
  ('?', 'Does the retry go through?', [
   ('yes, a game from "On server"', 'The game shows a bar in the place of its size. The card says "Downloading" with the bar and Cancel', 'e9'),
   ('yes, a disc of this game', 'The card shows the game, the disc and its size, then "Downloading" with a bar, and Cancel', 'g4'),
   ('no', 'The card stays: the game with its console and size, "Not downloaded" and the one reason, such as "Not enough storage", with Retry', None)]),
  ('?', 'Is the card left alone?', [
   ('yes', 'It stays up on every page until Retry is pressed, also after the app was closed', None),
   ('a more pressing matter', 'That card comes first. The row "Not downloaded" in Activity has the same reason', 'a2')]),
  ('?', 'Several cards at once?', [
   ('yes', 'One card at a time, the most pressing first', None),
   ('no', 'This card is up. Its red mark shows that a download failed', None)])]),
 ('g8b', 'A game: a restore failed', 'game', '8b', [
  (None, 0, 'Presses X', 'Nothing. The card has nothing to press', None),
  (None, 0, 'Presses A on the save\'s row, which shows Restore again', 'The restore is tried again. The card goes with the press', 'g1'),
  (None, 0, 'Presses B, Back', 'Back one level. The card goes with the press', 'e1'),
  ('?', 'Did the next try work?', [
   ('yes', 'The row shows a bar, then "Restored". Activity has a row "Restored"', 'g1'),
   ('no', 'The card comes up again: the game, "Not restored" and the one reason, such as "Save folder not reached". The row shows "Restore" and never "Restored"', None)]),
  ('?', 'Was a save replaced?', [
   ('no', 'The save in use stays as it was', None),
   ('several cards at once', 'One card at a time, the most pressing first, kept to this game and its emulator', None)])]),
 ('g8c', 'A game: a Delete was refused', 'game', '8c', [
  (None, 0, 'Presses X', 'Nothing. The card has nothing to press', None),
  (None, 0, 'Presses any button', 'The card goes with the next press. The game stays', 'g1'),
  ('?', 'Why was Delete refused?', [
   ('the server lacks the game', 'The card shows the game with its console and size, then "Not deleted" and "The server does not have this game"', None),
   ('the server cannot be asked', 'The card shows the game with its console and size, then "Not deleted" and "Server not reached"', None)]),
  ('?', 'Where was Delete pressed?', [
   ('on the game\'s page', 'The page stays as it was, with the game and its saves', 'g1'),
   ('in the list view', 'The emulator\'s page stays as it was, with the game in its list', 'e2')])]),
 ('g9', 'A game: several discs, before the download', 'game', '9', [
  ('Download', 0, 'Presses A on Download', 'The missing disc is downloaded. The bottom card shows the game, the disc and its size, then "Downloading" with a bar, and Cancel. "Download" is not shown while it runs. "Delete" keeps its place', 'g4'),
  ('Delete', 0, 'Presses A on Delete', 'The warning comes up, over the page', 'e5'),
  ('In use', 0, 'Presses A on the save in use', 'Nothing', None),
  ('RetroArch', 0, 'Presses B, Back', 'Back one level, to the emulator as it was left', 'e1'),
  (None, 0, 'Presses X', 'Nothing. No bottom card is up before the download', None),
  (None, 0, 'Presses LB, RB, Y, Select or Start', 'Nothing. This page has no tabs, no Search, no View and no gear', None),
  ('?', 'Are all discs here?', [
   ('yes', 'The page is like any other game\'s. "Download" is not shown', 'g1'),
   ('no', 'The line with the size says how many are here, such as "1 of 2 discs". "Download" stands beside "Delete", to its left. The game carries the tick while its save is synced', None)]),
  ('?', 'Does the download start?', [
   ('yes', 'The card comes up with the bar and Cancel. The mark is the arrow down', 'g4'),
   ('no', 'The card shows the game, "Not downloaded" and the one reason, with Retry', 'g8a')]),
  ('?', 'More than one disc missing?', [
   ('yes', '"Download" downloads the missing discs one after another. The card shows the disc that is downloading', 'g4'),
   ('no', 'The one missing disc is downloaded', None)])]),
 ('es1', 'An emulator\'s settings', 'settings-emulator', '1', [
  ('ARMSX2', 0, 'Presses B, Back', 'The emulator\'s page', 'e1'),
  ('Sync', 0, 'Presses A on Sync', 'The switch flips. It does not ask first. Off: the app leaves this emulator\'s folder and saves as they are, on the device and on the server. On again: it goes on where it was', None),
  ('Change', 0, 'Presses A on Saves', 'The folder browser opens for the saves folder', 'b1'),
  ('Change', 1, 'Presses A on Save states', 'The folder browser opens for the save states folder. Its right piece says "Save states folder"', 'b1'),
  ('Manage', 0, 'Presses A on Access', 'The Unlock page opens', None),
  (None, 0, 'Presses LB, RB, Y, Select or Start', 'Nothing. This page has no tabs, no Search and no View, and the settings are open', None),
  ('?', 'Has the emulator saved yet?', [
   ('yes', 'The folder rows show the folder, with Change', 'es4'),
   ('no', 'The folder rows say "Waiting for a first save", with Choose', 'es5')]),
  ('?', 'Does a row need the player?', [
   ('no', 'No mark on any row and no bottom card', None),
   ('yes', 'The row carries the red mark and Unlock or Choose. The bottom card has the same reason and button', 'es6'),
   ('two rows at once', 'One card is up. Unlock comes before Choose. When the first is settled, the card for the next comes up', 'es7a')]),
  ('?', 'Is Sync off?', [
   ('yes', 'The rows keep their folders and their buttons, and no row carries a mark. The one bottom card for this emulator says "Sync off", with "Turn on". It is the same card as on the emulator\'s page', 'e10'),
   ('no', 'The rows are as drawn', None)]),
  ('?', 'Is the emulator locked?', [
   ('yes', '"Access" shows "Locked by Android" with the red lock, and its button is "Unlock"', 'es8'),
   ('no', '"Access" shows "Unlocked" and "on this handheld", with "Manage"', None)])]),
 ('es2', 'An emulator\'s settings: RetroArch', 'settings-emulator', '2', [
  ('RetroArch', 0, 'Presses B, Back', 'The emulator\'s page', 'e1'),
  ('Sync', 0, 'Presses A on Sync', 'The switch flips', None),
  ('Saves', 0, 'Moves the highlight onto Saves or Save states', 'The highlight stops on the row. The row has no button, and A does nothing', None),
  ('PPSSPP core', 0, 'Moves the highlight onto a core\'s row', 'The highlight stops on the row. The row has no button, and A does nothing', None),
  ('Manage', 0, 'Presses A on Access', 'The Unlock page opens', None),
  ('?', 'Did RetroArch change its folder?', [
   ('yes', 'The app follows it by itself. The row shows the new folder. Activity has a row "Folder followed" with the reason', None),
   ('no', 'The rows stay as they are', None)]),
  ('?', 'Folder and settings reached?', [
   ('yes', 'The rows show the folder and "Set in RetroArch"', None),
   ('no', 'The row keeps its folder and says "Cannot be reached" in the place of "Set in RetroArch", with the red mark. It has no button, since its folders are set in RetroArch. The one button, Unlock or Choose, is on the bottom card', 'es9')]),
  ('?', 'Does a core keep its own folder?', [
   ('yes', 'It has a row under Save states, indented, with its folder and count', None),
   ('no', 'No row for it', None)])]),
 ('es4', 'A folder row: found', 'settings-emulator', '4', [
  ('Change', 0, 'Presses A on the row', 'The folder browser opens, on the places to start from', 'b1'),
  ('?', 'Is the folder still reached?', [
   ('yes', 'The row stays: the folder and how many saves. No mark', None),
   ('no', 'The row says "Cannot be reached" with the red mark and Choose', 'es6')]),
  ('?', 'Five openings, no new save?', [
   ('yes', 'The emulator was opened five times, each at least twelve hours after the one before, and no save changed. The row says "No new saves here" with the red mark and Choose', 'es6'),
   ('no', 'Nothing is shown', None)])]),
 ('es5', 'A folder row: waiting', 'settings-emulator', '5', [
  ('Choose', 0, 'Presses A on the row', 'The folder browser opens, on the places to start from', 'b1'),
  ('?', 'Is a first save made?', [
   ('yes', 'The app finds the folder. The row shows it', 'es4'),
   ('in 2 folders', 'The row says "Found in 2 folders" with the red mark and Choose', 'es6'),
   ('no', 'The row stays. No mark. Nothing is asked', None)])]),
 ('es6', 'A folder row: needs you', 'settings-emulator', '6', [
  ('Unlock', 0, 'Presses A on the locked row', 'The Unlock page opens. Unlock is done once, for every locked emulator', None),
  ('Choose', 0, 'Presses A on the row found in 2 folders', 'The folder browser opens', 'b1'),
  ('Choose', 1, 'Presses A on the row that cannot be reached', 'The folder browser opens', 'b1'),
  ('Choose', 2, 'Presses A on the row with no new saves', 'The folder browser opens', 'b1'),
  ('?', 'Is the row settled?', [
   ('yes', 'The row shows the folder. The mark and the bottom card are gone', 'es4'),
   ('no', 'The row keeps its mark. The bottom card has the same reason and button', 'es7a')])]),
 ('es7a', 'An emulator\'s settings: the bottom card', 'settings-emulator', '7a', [
  ('Unlock', 0, 'Presses X, Unlock', 'The Unlock page opens', None),
  ('?', 'Which reason does the row give?', [
   ('locked by Android', 'The emulator, "Saves locked by Android" and the red lock, then "Not synced" and "Unlock to sync its saves", with Unlock', None),
   ('one of the Choose reasons', 'The emulator, its reason and the red mark, then "Not synced" and "Choose its save folder", with Choose. X opens the folder browser', 'b1'),
   ('two rows at once', 'One card is up. Unlock comes before Choose. When the first is settled, the card for the next comes up', None),
   ('no row needs the player', 'No card for this emulator', 'es1')])]),
 ('es8', 'An emulator\'s settings: Access while locked', 'settings-emulator', '8', [
  ('Unlock', 0, 'Presses A on Access', 'The Unlock page opens. Unlock is done once and opens every locked emulator together', None),
  (None, 0, 'Presses X, Unlock, on the bottom card', 'The same page opens. The card has the same reason and the same button as the row', None),
  (None, 0, 'Presses B, Back', 'The emulator\'s page. Nothing is listed, and the same card is up there', 'e8a'),
  ('?', 'Is the emulator unlocked now?', [
   ('yes', '"Access" shows "Unlocked" and "on this handheld", with "Manage". The red lock and the bottom card are gone', 'es1'),
   ('no', 'The row stays: "Locked by Android" with the red lock and "Unlock". The bottom card stays', 'es7a')]),
  ('?', 'Are the folder rows locked too?', [
   ('yes', 'Each says "Locked by Android" with the red lock and has "Unlock". One Unlock opens them all', 'es6'),
   ('no', 'The folder rows are as they were', None)])]),
 ('es9', 'An emulator\'s settings: RetroArch needs you', 'settings-emulator', '9', [
  ('Choose', 0, 'Presses X, Choose', 'The folder browser opens at once, for RetroArch\'s save folder', 'b1'),
  ('Saves', 0, 'Moves the highlight onto Saves', 'The highlight stops on the row. The row has no button, and A does nothing. The one button is on the bottom card', None),
  ('Save states', 0, 'Moves the highlight onto Save states', 'The highlight stops on the row. The row has no button, and A does nothing', None),
  ('Sync', 0, 'Presses A on Sync', 'The switch flips. It does not ask first. With "Sync" off no row carries a mark, and the one card says "Sync off", with "Turn on"', None),
  ('Manage', 0, 'Presses A on Access', 'The Unlock page opens', None),
  ('RetroArch', 0, 'Presses B, Back', 'The emulator\'s page. The same card is up there, and the gear carries a red dot', 'e8a'),
  (None, 0, 'Presses LB, RB, Y, Select or Start', 'Nothing. This page has no tabs, no Search and no View, and the settings are open', None),
  ('?', 'Which button is on the card?', [
   ('a folder cannot be reached', 'The card shows "RetroArch", "Saves cannot be reached" and the red mark, then "Not synced" and "Choose its save folder", with Choose', None),
   ('the SD card is out', 'The card shows "RetroArch", "Saves cannot be reached" and the gray hourglass, then "Not synced" and "SD card not found". Nothing to press', 'p5'),
   ('locked by Android', 'The card shows "RetroArch", "Saves locked by Android" and the red lock, then "Not synced" and "Unlock to sync its saves", with Unlock', None)]),
  ('?', 'Is the row settled?', [
   ('yes', 'The row shows the folder and "Set in RetroArch". The mark and the bottom card are gone', 'es2'),
   ('no', 'The row keeps its folder, "Cannot be reached" and the red mark. The card stays', None)]),
  ('?', 'Is it a core\'s row?', [
   ('yes', 'The core\'s row shows the folder, under it "Cannot be reached", and the red mark. It has no button', None),
   ('no', 'The cores\' rows are as they were', None)])]),
 ('b1', 'The folder browser: places to start from', 'browser', '1', [
  ('This device', 0, 'Presses A on a place', 'The place opens. Its folders are listed', 'b2'),
  ('SD card', 0, 'Presses A on SD card', 'The place opens', None),
  ('App storage on this device', 0, 'Presses A on App storage', 'The place opens, if it can be opened', None),
  ('PPSSPP', 0, 'Presses B, Back', 'Back to the page the browser was opened from. Nothing is changed', None),
  (None, 0, 'Presses LB, RB, Y, Select or Start', 'Nothing. This page has no tabs, no Search and no View', None),
  ('?', 'Can the place be opened?', [
   ('yes', 'Its folders are listed, those that hold saves first', 'b2'),
   ('no', 'The bottom card says "Cannot be opened"', 'b5c')]),
  ('?', 'Does the handheld have an SD card?', [
   ('yes', 'The four places, the one this emulator normally saves in first. No bottom card', None),
   ('no', 'The two places on the SD card are not listed', None)]),
  ('?', 'Is app storage still being asked for?', [
   ('yes', 'The other places are there at once and can be opened. What is found joins the list, and the highlight stays where it is', None),
   ('no', 'Every place is listed', None)]),
  ('?', 'Was it opened from the emulator\'s settings?', [
   ('yes', 'Back carries the emulator\'s icon and name', None),
   ('no, from a bottom card or Disko', 'Back has no name, and the emulator\'s icon and name stand at the right, before "Saves folder"', None)]),
  ('?', 'Which folder is being chosen?', [
   ('a saves folder', 'The right piece says "Saves folder". A folder says how many saves the app finds in it', 'b2'),
   ('a save states folder', 'The right piece says "Save states folder". A folder says how many save states the app finds in it', 'b6'),
   ('a games folder', 'Opened from Settings, Back says "Settings" at the places to start from. The right piece says "Add folder", or the name of the folder that is changed. A folder says how many games the app finds in it', 'b10')])]),
 ('b2', 'The folder browser: inside a folder', 'browser', '2', [
  ('SAVEDATA', 0, 'Presses A on a folder', 'The folder opens', 'b3'),
  ('TEXTURES', 0, 'Presses A on a dimmed folder', 'The folder opens. The card says "No saves here"', 'b5a'),
  ('This device', 0, 'Taps a step of the way walked', 'That folder is shown. The highlight never stands on a step', None),
  ('Select', 0, 'Presses X, Select', 'The folder stood in is chosen. The app looks for saves in it and below it. The page the browser was opened from is shown again. In the emulator\'s settings the folder row is found: it shows the chosen folder, and how many saves when there are some', 'es4'),
  (None, 0, 'Presses B, Back', 'Up one folder', None),
  ('?', 'Are the folders counted?', [
   ('yes', 'Those that hold saves stand first, and each row has its count', None),
   ('not yet', 'The names are there, A to Z, and the counts are filled in as they come. The card is this folder, with "Counting"', 'b9')]),
  ('?', 'Where are the saves?', [
   ('in folders below', 'The card shows the count and "in the folders below", with the folder mark', None),
   ('in this folder', 'The card shows the count and "in this folder", with the tick', 'b3'),
   ('none here or below', 'The card says "No saves here"', 'b5a'),
   ('an added save states folder', 'The card shows the count, with Remove and Select', 'b5b')]),
  ('?', 'Is it the top of a storage?', [
   ('yes', 'It has no card of its own and no Select. A storage is not a folder to take', None),
   ('no', 'The card is the folder stood in', None)]),
  ('?', 'May the app read the folder?', [
   ('yes', 'The row says how many saves or files it holds, or "empty"', None),
   ('no', 'The folder is not listed. An emulator\'s own storage is reached through the two App storage places', None)]),
  ('?', 'Another matter needs the card?', [
   ('yes', 'The card stays the folder\'s. The other card comes up on the page the player goes back to', None),
   ('no', 'The card is the folder stood in', None)])]),
 ('b3', 'The folder browser: the folder that holds the saves', 'browser', '3', [
  ('Select', 0, 'Presses X, Select', 'This folder is chosen. The app looks for saves in it and below it. The page the browser was opened from is shown again, with the row found. Choosing another folder than the one in use does not ask first. The saves in the folder left behind stay where they are', 'es4'),
  ('ULUS10336DATA00', 0, 'Presses A on a folder', 'The folder opens. A folder that holds no folders has no rows. The way walked and the card with Select are there, and the highlight stands on nothing. With Remove on the card it stands there', None),
  ('PSP', 0, 'Taps a step of the way walked', 'That folder is shown. The highlight never stands on a step', 'b2'),
  ('This device', 0, 'Taps the first step', 'That folder is shown', None),
  (None, 0, 'Presses B, Back', 'Up one folder', 'b2'),
  ('?', 'Is the way longer than its line?', [
   ('yes', 'It wraps onto a second line', None),
   ('no', 'The way stands on one line, the step stood in marked', None)])]),
 ('b5a', 'The folder browser: no saves here', 'browser', '5a', [
  ('Select', 0, 'Presses X, Select', 'The folder is chosen. It does not ask first. The app finds the saves there once the emulator writes one. The page the browser was opened from is shown again', None),
  ('?', 'Is the folder left with B?', [
   ('yes', 'Up one folder. The card is that folder\'s', 'b2'),
   ('no', 'The card stays', None)])]),
 ('b5b', 'The folder browser: an added save states folder', 'browser', '5b', [
  ('Remove', 0, 'Presses down from the last row, onto Remove, and presses A', 'The app no longer looks in that folder for save states. The folder and its files stay on the handheld. It does not ask first', None),
  ('Select', 0, 'Presses X, Select', 'This folder is chosen. The app looks for save states in it and below it. The page the browser was opened from is shown again', None)]),
 ('b5c', 'The folder browser: a place cannot be opened', 'browser', '5c', [
  ('?', 'Connected to Wi-Fi once?', [
   ('yes', 'The card is gone. The place opens when it is pressed', 'b1'),
   ('no', 'The card stays: "Cannot be opened", "Connect to Wi-Fi once". Nothing to press', None)])]),
 ('b6', 'The folder browser: a save states folder', 'browser', '6', [
  ('PPSSPP_STATE', 0, 'Presses A on a folder', 'The folder opens. The card counts its save states, such as "4 save states", with "in this folder" and the tick', None),
  ('SAVEDATA', 0, 'Presses A on a dimmed folder', 'The folder opens. The app finds no save states in it, and the card says "No save states here"', 'b8'),
  ('This device', 0, 'Taps a step of the way walked', 'That folder is shown. The highlight never stands on a step', None),
  ('Select', 0, 'Presses X, Select', 'The folder stood in is chosen. The app looks for save states in it and below it. The emulator\'s settings are shown again, with the "Save states" row found', 'es4'),
  (None, 0, 'Presses B, Back', 'Up one folder. From the first folder that is the places to start from', 'b1'),
  (None, 0, 'Presses LB, RB, Y, Select or Start', 'Nothing. This page has no tabs, no Search and no View', None),
  ('?', 'Where are the save states?', [
   ('in folders below', 'The card shows the count and "in the folders below", with the folder mark', None),
   ('in this folder', 'The card shows the count and "in this folder", with the tick', None),
   ('none here or below', 'The card says "No save states here". A folder that holds none says how many files it holds, as any other', 'b8'),
   ('an added save states folder', 'The card shows the count, with Remove and Select', 'b5b')])]),
 ('b7', 'The folder browser: a games folder, changed', 'browser', '7', [
  ('Remove', 0, 'Presses down from the last row, onto Remove, and presses A', 'The app no longer looks in that folder for games. The folder and its games stay on the handheld. It does not ask first. The "Games" part of Settings is shown again without that folder', 'st3b'),
  ('Select', 0, 'Presses X, Select', 'The folder stood in takes the place of that row\'s folder. The "Games" part of Settings is shown again', 'st5'),
  ('gba', 0, 'Presses A on a folder', 'The folder opens. The card says how many games the app finds, with "in this folder"', None),
  ('bios', 0, 'Presses A on a dimmed folder', 'The folder opens. The app finds no games in it. The card has Select', None),
  ('SD card', 0, 'Taps a step of the way walked', 'That folder is shown. The highlight never stands on a step', None),
  (None, 0, 'Presses B, Back', 'Up one folder. On the places to start from, B goes back to "Games" in Settings, and nothing is changed', 'b1'),
  (None, 0, 'Presses LB, RB, Y, Select or Start', 'Nothing. This page has no tabs, no Search and no View', None),
  ('?', 'Is the folder in use?', [
   ('yes', '"Remove" stands on the card beside "Select"', None),
   ('no', 'The card has "Select" and nothing else', None)]),
  ('?', 'Was it the last games folder?', [
   ('yes', 'In "Games", "Games folder" says "No games folder" and has Choose. On the other pages the bottom card says "Games not found", with Choose', 'st3b'),
   ('no', '"Games" lists the folders that are left', 'st3b')])]),
 ('b8', 'The folder browser: no save states here', 'browser', '8', [
  ('Select', 0, 'Presses X, Select', 'The folder is chosen. It does not ask first. The app finds the save states there once the emulator writes one. The emulator\'s settings are shown again, with the "Save states" row found', 'es4'),
  ('?', 'Is the folder left with B?', [
   ('yes', 'Up one folder. The card is that folder\'s', 'b6'),
   ('no', 'The card stays', None)])]),
 ('a1', 'Activity', 'activity', '1', [
  ('The Minish Cap', 0, 'Presses A on a row about a game', 'That game\'s page opens, in the emulator it was played in. When the game is not on this device, that emulator opens on its "On server" tab. B leads back to the row', 'g1'),
  ('RetroArch', 0, 'Presses A on a row about an emulator', 'That emulator opens', 'e1'),
  ('Filter', 0, 'Presses Y, or taps Filter', 'The menu of Filter opens under it, with the highlight on the choice that is on', 'a6'),
  ('Home', 0, 'Presses LB', 'Home', 'h1'),
  ('Settings', 0, 'Presses RB', 'Settings', 'st1'),
  (None, 0, 'Presses Select', 'Nothing. Activity has one view', None),
  (None, 0, 'Taps Disko, top left', 'Nothing. He cannot be pressed, and the highlight never stands on him', None),
  ('?', 'Has the app done anything yet?', [
   ('yes', 'One row for each thing, by day, the newest first', None),
   ('no', 'The page shows the one line "No activity". Filter is there', 'a4')]),
  ('?', 'Is a day older than yesterday?', [
   ('yes', 'Its heading is its date, the weekday and the day, such as "Monday, December 21"', 'a5'),
   ('no', 'Its heading is "Today" or "Yesterday"', None)]),
  ('?', 'Is the emulator of a row not installed?', [
   ('yes', 'Nothing opens. "Not installed" stands in the row for a moment, in the place of what happened', None),
   ('no', 'The row opens what it is about', None)]),
  ('?', 'Did the app find a games folder?', [
   ('yes', 'A row "Folder added" with its name and where it is. A on it opens the part Games of Settings, and B leads back to the row', 'st3b'),
   ('no', 'No such row', None)]),
  ('?', 'Same thing several times on end?', [
   ('yes', 'One row, with the number after the word, such as "Uploaded ×3". It shows the time of the last of them', None),
   ('no', 'One row each', None)]),
  ('?', 'Anything for the bottom card?', [
   ('yes', 'It comes up as on every page. X presses its button', None),
   ('no', 'No card. No row has a button', None)])]),
 ('a2', 'Activity: Saves', 'activity', '2', [
  ('Saves', 0, 'Presses Y, or taps the button, which says the choice that is on', 'The menu opens, with the highlight on "Saves". "All" brings back every row', 'a6'),
  ('The Minish Cap', 0, 'Presses A on a row about a game', 'That game\'s page opens, in the emulator it was played in. When the game is not on this device, that emulator opens on its "On server" tab. B leads back to the row', 'g1'),
  ('Server', 0, 'Presses A on the row about the server', 'The part Server of Settings opens. B leads back to the row', 'st3a'),
  ('Home', 0, 'Presses LB', 'Home', 'h1'),
  ('Settings', 0, 'Presses RB', 'Settings', 'st1'),
  ('?', 'Did anything go wrong?', [
   ('yes', 'A row in red for each, with its one reason, among the others. No row has a button', None),
   ('no', 'Only the other rows', None)]),
  ('?', 'Does it still need the player?', [
   ('yes', 'It is in the bottom card, on Home and at Disko, with its button', 'h1'),
   ('no', 'The row is a record only. It stays as it is once the problem is settled. What happened after it is a row of its own', None)])]),
 ('a4', 'Activity: nothing in it', 'activity', '4', [
  ('Filter', 0, 'Presses Y, or taps Filter', 'The menu opens, with the highlight in it. A choice without rows shows the same one line', 'a6'),
  ('No activity', 0, 'Presses the D-pad or A', 'Nothing. The line cannot be pressed, and the highlight stands on nothing', None),
  ('Home', 0, 'Presses LB', 'Home', 'h1'),
  ('Settings', 0, 'Presses RB', 'Settings', 'st1'),
  (None, 0, 'Presses Select', 'Nothing. Activity has one view', None),
  (None, 0, 'Taps Disko, top left', 'Nothing. He cannot be pressed, and the highlight never stands on him', None),
  ('?', 'Has the app done anything now?', [
   ('yes', 'One row for it, under "Today"', 'a1'),
   ('no', 'The page is the one line "No activity"', None)]),
  ('?', 'Anything for the bottom card?', [
   ('yes', 'It comes up as on every page. X presses its button', None),
   ('no', 'No card', None)])]),
 ('a5', 'Activity: older days and "Sync on"', 'activity', '5', [
  ('ARMSX2', 0, 'Presses A on the row "Sync on"', 'That emulator opens', 'e1'),
  ('ARMSX2', 1, 'Presses A on the row "Sync off"', 'That emulator opens, as it stands now. The row is a record', 'e1'),
  ('The Minish Cap', 0, 'Presses A on a row about a game', 'That game\'s page opens, in the emulator it was played in. When the game is not on this device, that emulator opens on its "On server" tab. B leads back to the row', 'g1'),
  ('Filter', 0, 'Presses Y, or taps Filter', 'The menu opens. "Sync off" and "Sync on" stand under "All" only', 'a6'),
  ('Home', 0, 'Presses LB', 'Home', 'h1'),
  ('Settings', 0, 'Presses RB', 'Settings', 'st1'),
  (None, 0, 'Presses Select', 'Nothing. Activity has one view', None),
  ('?', 'How old is the day?', [
   ('today or yesterday', 'Its heading is "Today" or "Yesterday"', None),
   ('older', 'Its heading is its date, the weekday and the day, such as "Monday, December 21"', None),
   ('more than thirty days', 'Its rows leave the record without a word', None)]),
  ('?', 'Is an emulator turned on again?', [
   ('yes', 'A row of its own: the emulator\'s mark and name, no second line, and "Sync on". The row "Sync off" stays as it is', None),
   ('no', 'The row "Sync off" is the last about it', 'e10')]),
  ('?', 'Anything for the bottom card?', [
   ('yes', 'It comes up as on every page. X presses its button', None),
   ('no', 'No card. No row has a button', None)])]),
 ('st1', 'Settings', 'settings', '1', [
  ('Server', 0, 'Presses A on Server', 'That part opens', 'st3a'),
  ('Emulators', 0, 'Presses A on Emulators', 'That part opens', 'st2'),
  ('Games', 0, 'Presses A on Games', 'That part opens', 'st3b'),
  ('Appearance', 0, 'Presses A on Appearance', 'That part opens', 'st3c'),
  ('Permissions', 0, 'Presses A on Permissions', 'That part opens', 'st3d'),
  ('Help', 0, 'Presses A on Help', 'That part opens', 'st17'),
  ('More', 0, 'Presses A on More', 'That part opens', 'st3e'),
  ('Activity', 0, 'Presses LB', 'Activity', 'a1'),
  ('Home', 0, 'Presses LB twice', 'Home', 'h1'),
  ('?', 'Is a permission still to allow?', [
   ('yes, one that sync needs', 'Permissions says how many, such as "2 to allow", with the red mark before it', None),
   ('yes, only others', 'Permissions says how many, without a mark', None),
   ('no', 'No mark. The row says "All allowed"', None)]),
  ('?', 'Server, emulators, games found?', [
   ('yes', 'Each row says how it stands in a few words', None),
   ('some emulators locked', '"Emulators" says how many, such as "4 found · 2 locked", with the red lock before it', 'st10'),
   ('no server connected', '"Server" says "Not connected" and carries the red mark', None),
   ('no emulator found', '"Emulators" says "No emulators found"', None),
   ('no games folder', '"Games" says "No games folder"', None)]),
  ('?', 'Anything for the bottom card?', [
   ('yes', 'It comes up as on every page. An emulator that needs the player is not settled in Settings. The card carries Unlock or Choose, and one press leads to the Unlock page or to the folder browser. A part whose own row has the button leaves the card out', None),
   ('no', 'No card', None)])]),
 ('st2', 'Settings: inside a part, Emulators', 'settings', '2', [
  ('Settings', 0, 'Presses B, Back', 'The seven rows, with the highlight on the row that was opened', 'st1'),
  ('App storage', 0, 'Presses A on App storage', 'Nothing. It is unlocked, and the row has no button', None),
  ('Save states', 0, 'Presses A on Save states', 'The switch flips, for all supported emulators. The row says "On" or "Off"', None),
  ('Disko', 0, 'Presses A on Disko', 'His own page opens', 'st13'),
  ('Earlier saves', 0, 'Presses left or right on Earlier saves', 'Left is minus, right is plus. The number stands between the two. It is one of four numbers: 5, 10, 20 or 50. At 5 minus is dimmed, and at 50 plus is dimmed', None),
  (None, 0, 'Presses LB or RB', 'Nothing. Inside a part there are no tabs. B goes back to the seven rows first', None),
  ('?', 'Is the number made smaller?', [
   ('yes', 'A warning asks first, with Cancel highlighted. It names the number, as in "Keep 5?", with Cancel and "Keep fewer". It comes at the first press of minus. Further presses of minus do not ask again while the player stays in the part', 'st8'),
   ('no', 'The number changes at once', None)]),
  ('?', 'Is app storage unlocked?', [
   ('yes', 'The row says "Unlocked" and has no button', None),
   ('no emulator needs it', 'The row says "Not needed" and has no button', 'st15'),
   ('no', 'The row says "Locked by Android" with the red lock. Its button is Unlock, which opens the Unlock page', 'st10')]),
  ('?', 'Is Disko switched off?', [
   ('yes', 'His row says "Off · saves still sync"', 'st15'),
   ('no', 'His row says "On · while an emulator is open"', None)])]),
 ('st3a', 'Settings: Server', 'settings', '3a', [
  ('Change', 0, 'Presses A on Address', 'The server page opens, by itself, showing the server that is connected, with "Use another" (Setup, drawing 3.14)', None),
  ('Open', 0, 'Presses A on Server website', 'The server\'s website opens in the browser', None),
  ('Devices', 0, 'Moves the highlight onto Devices', 'Nothing to press. One line for each device: its name, and its last save at the right', None),
  ('?', 'Opened from a row of Activity?', [
   ('yes', 'B leads back to that row', 'a1'),
   ('no', 'B leads back to the seven rows', 'st1')]),
  ('?', 'Is a server connected?', [
   ('yes', 'Address shows it. Devices lists each device', None),
   ('it no longer accepts this device', 'A row "Server" stands first, with the red mark, "Not connected" and Connect', 'st20'),
   ('no', '"Address" says "Not connected", carries the red mark and has the button Connect, which opens the server page. "Server website" and "Devices" are not shown', 'st9')])]),
 ('st3b', 'Settings: Games', 'settings', '3b', [
  ('Change', 0, 'Presses A on a games folder', 'The folder browser opens in that folder, with Remove and Select in view. Its right piece is the folder\'s name', 'b7'),
  ('Choose', 0, 'Presses A on Add folder', 'The folder browser opens, named "Add folder". "Select" there adds the folder to the games folders', 'b10'),
  ('Open', 0, 'Presses A on Set up game library', 'The game library page of setup opens, by itself. Leaving that page leads back to "Games"', None),
  ('?', 'Did the app find a folder by itself?', [
   ('yes', 'It has its row here like any other, and Activity has a row "Folder added". One that was taken away is not added again by the app', None),
   ('no', 'The rows stay as they are', None)]),
  ('?', 'How many games folders?', [
   ('one', 'One row, named by the folder, with the icon of its storage and how many games are in it. Under it stand "Add folder" and "Set up game library"', None),
   ('several', 'One such row for each, with "Change". Under them stand "Add folder" and "Set up game library". A folder is taken away in the folder browser', 'st5'),
   ('none found', '"Games folder" says "No games folder" and has the button Choose, which opens the folder browser', 'b10')]),
  ('?', 'Has the folder been read yet?', [
   ('yes', 'Its row says how many games are in it. "0 games" is said only then', None),
   ('no, it was just added', 'Its row says "reading" in the place of the number, as in "ROMs" with "reading"', None)])]),
 ('st3c', 'Settings: Appearance', 'settings', '3c', [
  ('Theme', 0, 'Presses A on Theme', 'The other one is taken. The look changes at once', None),
  ('Light', 0, 'Presses right on Theme, or taps Light', 'The choice moves. The look changes at once. The chosen one is marked', None),
  ('Dark', 0, 'Presses left on Theme, or taps Dark', 'The choice moves. The look changes at once. The chosen one is marked', None),
  ('Color', 0, 'Presses left or right on Color, or taps one of the eight colors', 'The choice moves. The look changes at once. The chosen one is marked. A goes to the next color, and from the last to the first', None)]),
 ('st3d', 'Settings: Permissions', 'settings', '3d', [
  ('Allow', 0, 'Presses A on Background', 'Android\'s own screen opens. Back in the app, an allowed row has a gray check and "Allowed", and no button', None),
  ('Allow', 1, 'Presses A on Usage access', 'Android\'s own screen opens, the same for this row', None),
  ('Files', 0, 'Presses A on a row that is allowed', 'Nothing. It has nothing to press', None),
  ('?', 'Can sync do without it?', [
   ('no: Files, Background', 'While it is to allow, the row has the red mark and Allow', None),
   ('yes: the other three', 'While it is to allow, the row has Allow and no mark', None)])]),
 ('st3e', 'Settings: More', 'settings', '3e', [
  ('Open', 0, 'Presses A on Setup', 'Setup opens again. Nothing is erased', None),
  ('Sign out', 1, 'Presses A on Sign out', 'A warning asks first, with Cancel highlighted: "Sign out?", "The app forgets the server. Your saves, games and earlier saves stay.", with Cancel and "Sign out"', 'st7'),
  ('Reset', 0, 'Presses A on Reset app', 'The warning comes up', 'st4'),
  ('Open', 1, 'Presses A on About', 'About opens, with Back and "More", and "About" on the right. It holds two rows: the app\'s name with its version, and "License"', 'st6'),
  ('?', 'Is a server connected?', [
   ('yes', 'The row "Sign out" has its button', None),
   ('no', 'The row "Sign out" says "Not connected" and has Connect', 'st14')])]),
 ('st4', 'Settings: the warning', 'settings', '4', [
  ('Cancel', 0, 'Presses A on Cancel, or B', 'The warning closes. Nothing is forgotten. Cancel is highlighted first', 'st3e'),
  ('Reset', 1, 'Moves to Reset and presses A', 'The app forgets the server, the folders, Unlock and the earlier saves it kept. The saves and games stay. The warning closes, and "More" is shown, with "Not connected" and Connect on the row "Sign out"', 'st14'),
  ('?', 'Is the button pressed a second time?', [
   ('yes', 'Nothing more. No act is confirmed by a second press', None),
   ('no', 'The warning waits in the middle, the page behind it dimmed', None)])]),
 ('st5', 'Settings: Games, several folders', 'settings', '5', [
  ('Change', 0, 'Presses A on the first folder', 'The folder browser opens in that folder. "Select" puts the folder stood in in the place of this row\'s folder', 'b7'),
  ('Change', 1, 'Presses A on the second folder', 'The folder browser opens in that folder, the same for this row', 'b7'),
  ('Choose', 0, 'Presses A on Add folder', 'The folder browser opens, named "Add folder". "Select" there adds the folder to the games folders', 'b10'),
  ('Open', 0, 'Presses A on Set up game library', 'The game library page of setup opens, by itself. Leaving that page leads back to "Games"', None),
  ('Settings', 0, 'Presses B, Back', 'The seven rows, with the highlight on "Games". The row says the number of folders and the games of all of them, such as "2 folders · 4,229 games"', 'st1'),
  (None, 0, 'Presses LB or RB', 'Nothing. Inside a part there are no tabs. B goes back to the seven rows first', None),
  ('?', 'Is a folder to be taken away?', [
   ('yes', '"Change" on its row, and then "Remove" on the card of that folder in the folder browser. No row of "Games" has a button that removes', 'b7'),
   ('no', 'The rows stay as they are', None)]),
  ('?', 'How many folders are left?', [
   ('several', 'One row for each', None),
   ('one', 'One row. "Add folder" and "Set up game library" stay under it', 'st3b'),
   ('none', '"Games folder" says "No games folder" and has the button Choose, which opens the folder browser', 'st3b')])]),
 ('st6', 'Settings: About', 'settings', '6', [
  ('PixelRelay', 0, 'Moves the highlight onto the name', 'The highlight stops on the row. With no newer version the row has nothing to press, and A does nothing', None),
  ('?', 'Is a newer version there?', [
   ('yes', 'The row names it and has Update', 'st16'),
   ('no, or no answer', 'The row shows the app\'s version alone. Nothing is said', None)]),
  ('License', 0, 'Moves the highlight onto License', 'The highlight stops on the row. The row has nothing to press, and A does nothing', None),
  ('More', 0, 'Presses B, Back', '"More", with the highlight on "About"', 'st3e'),
  (None, 0, 'Presses LB or RB', 'Nothing. Inside a part there are no tabs. B goes back first', None),
  ('?', 'Is it a development build?', [
   ('yes', 'A third row, "Developer tools", with Open', 'st11'),
   ('no', 'The three rows. The app users get has no developer tools', None)])]),
 ('st7', 'Settings: the Sign out warning', 'settings', '7', [
  ('Cancel', 0, 'Presses A on Cancel, or B', 'The warning closes. Nothing is changed. Cancel is highlighted first', 'st3e'),
  ('Sign out', 2, 'Moves to Sign out and presses A', 'The app forgets the server. The saves, games and earlier saves stay. The warning closes, and "More" is shown, with "Not connected" and Connect on the row "Sign out"', 'st14'),
  ('?', 'Is the button pressed a second time?', [
   ('yes', 'Nothing more. No act is confirmed by a second press', None),
   ('no', 'The warning waits in the middle, the page behind it dimmed', None)]),
  ('?', 'Is another server wanted?', [
   ('yes', 'Connect opens the server page, where another server is connected. "Change" beside the address leads there too, with "Use another" (Setup, drawing 3.15)', None),
   ('no', 'The app stays signed out. Saves are not synced until a server is connected', None)])]),
 ('st8', 'Settings: the warning for fewer earlier saves', 'settings', '8', [
  ('Cancel', 0, 'Presses A on Cancel, or B', 'The warning closes. The number stays as it was. Cancel is highlighted first', 'st2'),
  ('Keep fewer', 0, 'Moves to Keep fewer and presses A', 'The number goes one step down. Earlier saves beyond the number kept are cleared from this handheld. The saves stay. The warning closes', 'st2'),
  ('?', 'Is minus pressed again?', [
   ('yes, in the same visit', 'The number goes down at once. It does not ask again while the player stays in the part', 'st2'),
   ('yes, after the part was left', 'The warning asks again, at the first press of minus', None),
   ('no', 'The number stays', None)]),
  ('?', 'Is the button pressed a second time?', [
   ('yes', 'Nothing more. No act is confirmed by a second press', None),
   ('no', 'The warning waits in the middle, the page behind it dimmed. The row still shows the number as it was', None)])]),
 ('st9', 'Settings: Server, no server connected', 'settings', '9', [
  ('Connect', 0, 'Presses A on Address', 'The server page opens, by itself, with the two ways to a server. Back leads to "Server" (Setup, drawing 3.15)', None),
  ('Settings', 0, 'Presses B, Back', 'The seven rows. "Server" says "Not connected" and carries the red mark', 'st1'),
  (None, 0, 'Presses LB or RB', 'Nothing. Inside a part there are no tabs. B goes back to the seven rows first', None),
  ('?', 'Is a server connected now?', [
   ('yes', '"Address" shows the server\'s address and has "Change". "Server website" and "Devices" are shown. The mark is gone', 'st3a'),
   ('no', '"Address" says "Not connected" with the red mark and Connect. No bottom card says it here a second time', None)])]),
 ('st20', 'Settings: Server, it no longer accepts this device', 'settings', '20', [
  ('Connect', 0, 'Presses A on Server', 'The server page opens, by itself, with a code for that same server. Back leads to "Server"', None),
  ('Change', 0, 'Presses A on Address', 'The warning "Sign out?" comes up. After Sign out the server page opens, for another server. Cancel changes nothing', None),
  ('Open', 0, 'Presses A on Server website', 'The server\'s website opens in the browser', None),
  ('Settings', 0, 'Presses B, Back', 'The seven rows. "Server" says "Not connected" and carries the red mark', 'st1'),
  ('?', 'Is the code approved?', [
   ('yes', 'The row "Server" is gone, and "Devices" lists each device', 'st3a'),
   ('no', 'The rows stay as they are', None)])]),
 ('st10', 'Settings: Emulators, app storage locked', 'settings', '10', [
  ('Unlock', 0, 'Presses A on App storage', 'The Unlock page opens. Unlock is done once, for all emulators', None),
  ('Save states', 0, 'Presses A on Save states', 'The switch flips, for all supported emulators. The row says "On" or "Off"', None),
  ('Disko', 0, 'Presses A on Disko', 'His own page opens', 'st13'),
  ('Earlier saves', 0, 'Presses left or right on Earlier saves', 'Left is minus, right is plus. A smaller number asks first', 'st8'),
  ('Settings', 0, 'Presses B, Back', 'The seven rows. "Emulators" says how many are locked, as in "4 found · 2 locked", with the red lock', 'st1'),
  (None, 0, 'Presses LB or RB', 'Nothing. Inside a part there are no tabs. B goes back to the seven rows first', None),
  ('?', 'Is app storage unlocked now?', [
   ('yes', 'The row says "Unlocked" and has no button. The red lock is gone', 'st2'),
   ('no', 'The row says "Locked by Android" with the red lock and "Unlock". No bottom card says it here a second time', None)])]),
 ('st11', 'Settings: Developer tools, development build', 'settings', '11', [
  ('Show', 0, 'Presses A on Disko at the edge', 'Disko is shown at the edge of the screen in the next of his answers, and the row names it. Nothing is changed by it', None),
  ('Detailed logging', 0, 'Presses A on Detailed logging', 'The switch flips. On: the app also writes into its logs how long the parts of a look take, for one hour, and the row says "On" and the minutes left. After the hour the switch is off again by itself', None),
  ('No new save: openings', 0, 'Presses left or right on No new save: openings', 'Left is minus, right is plus, one at a time between 1 and 20. At any number but 5 the row adds "usually 5"', None),
  ('No new save: hours apart', 0, 'Presses left or right on No new save: hours apart', 'Left is minus, right is plus, from 0 to 72 hours. At 0 the row says "Every opening". At any number but 12 the row adds "usually 12"', None),
  ('Open', 0, 'Presses A on Mascot', 'A page named "Mascot" opens. It shows Disko in each of his seven looks, each with its name', 'st12'),
  ('Open', 1, 'Presses A on Setup', 'Setup opens again, as from "More". No data is erased', None),
  ('Crash', 0, 'Presses A on Test crash', 'The app closes at once, as a crash does. It does not ask first. The saves, the games and the settings stay', None),
  ('About', 0, 'Presses B, Back', 'About, with the highlight on "Developer tools"', 'st6'),
  (None, 0, 'Presses LB or RB', 'Nothing. Inside a part there are no tabs. B goes back first', None),
  ('?', 'Is a number at its end?', [
   ('yes', 'Minus is dimmed at the lowest number, and plus at the highest. The press does nothing', None),
   ('no', 'The number goes one step, and the row shows it at once', None)]),
  ('?', 'Is it a development build?', [
   ('yes', 'About has the row that opens this page', None),
   ('no', 'There is no way to this page, and it is not in the app', None)])]),
 ('st12', 'Settings: Mascot', 'settings', '12', [
  ('Developer tools', 0, 'Presses B, Back', 'Developer tools, with the highlight on "Mascot"', 'st11'),
  ('Playing', 0, 'Presses A, or taps a card', 'Nothing. The cards cannot be pressed, and nothing is highlighted', None),
  (None, 0, 'Presses LB or RB', 'Nothing. Inside a part there are no tabs. B goes back first', None),
  ('?', 'Which screen is it?', [
   ('wide', 'Four cards in a row, then three. In order: "Playing", "Syncing", "Carrying", "Done", "Decision needed", "Asleep", "Happy"', None),
   ('nearly square', 'Three cards in a row, then three, then one, in the same order', None)])]),
 ('h12', 'Home: carousel view, an emulator in the middle', 'home', '12', [
  ('RetroArch', 0, 'Presses A on the emulator in the middle', 'The emulator opens, on its Played tab, as a list', 'e2'),
  ('The Legend of Zelda: The Minish Cap', 0, 'Presses left, or taps Last played', 'Last played comes to the middle and is the large one. It stays wide at the side and in the middle', 'h3'),
  ('ARMSX2', 0, 'Presses right, or taps the next card', 'The next emulator comes to the middle', None),
  ('Activity', 0, 'Presses RB', 'Activity', 'a1'),
  (None, 0, 'Presses Select, View, top right', 'The cards as a grid. The view the player chose is kept', 'h1'),
  ('?', 'What does the middle card add?', [
   ('it is an emulator', 'How many games were played in it, and its last save', None),
   ('it is Last played', 'Nothing more than its mark, "Last played" and the time', 'h3')])]),
 ('e15', 'An emulator: the games are being read', 'emulator', '15', [
  (None, 0, 'Presses B, Back', 'Home', 'h1'),
  ('On device', 0, 'Presses RB', 'The On device tab. It says the same until the games have been read', None),
  ('On server', 0, 'Presses RB twice', 'The On server tab. It says the same until the games have been read', None),
  ('?', 'Have the games been read?', [
   ('yes, and there are some', 'The games are listed', 'e2'),
   ('yes, and there are none', 'The one line of the tab: "No games played" or "No games found"', None),
   ('not yet', '"Reading your games" stays, with the moving bar', None)]),
  ('?', 'Does it take longer than a moment?', [
   ('yes', 'The sign comes up after a quarter of a second', None),
   ('no', 'The games are there and no sign is seen', 'e2')])]),
 ('e16', 'An emulator: On server, server not reached', 'emulator', '16', [
  (None, 0, 'Presses B, Back', 'Home', 'h1'),
  ('Played', 0, 'Presses LB twice', 'The games played', 'e2'),
  ('On device', 0, 'Presses LB', 'The games on this device', 'e4'),
  (None, 0, 'Presses X', 'Nothing. The card has nothing to press', None),
  ('?', 'Is the server back?', [
   ('yes', 'The games of the server are listed, and the card goes', 'e3'),
   ('no', 'The line and the card stay. "No games found" is never said while the server cannot be asked', None)])]),
 ('g11', 'A game: the saves are being read', 'game', '11', [
  ('melonDS', 0, 'Presses B, Back', 'Back one level, to the emulator as it was left', 'e1'),
  ('Delete', 0, 'Presses A on Delete', 'The warning comes up, over the page', 'e5'),
  ('?', 'What does the server answer?', [
   ('it holds saves', 'They are listed, the newest first', 'g1'),
   ('it holds none', 'The one line "No saves yet"', 'g7'),
   ('it cannot be asked', 'The one line "Server not reached"', None)]),
  ('?', 'Is a save on this device?', [
   ('yes', 'It is listed at once, and what the server holds joins it. No sign is shown', 'g1'),
   ('no', 'The sign stands until the server has answered', None)])]),
 ('b9', 'The folder browser: being counted', 'browser', '9', [
  ('SYSTEM', 0, 'Presses A on a folder that is not counted yet', 'The folder opens, and the card is that folder\'s at once', None),
  ('Select', 0, 'Presses X, Select', 'The folder stood in is chosen. The count is not waited for', 'es4'),
  (None, 0, 'Presses B, Back', 'Up one folder. The card is that folder\'s at once', None),
  ('?', 'Are all folders counted?', [
   ('yes, nothing was moved', 'Those that hold saves come first, and the highlight stands on the first', 'b2'),
   ('yes, the player has moved', 'Every folder stays where it is, with its count', None),
   ('not yet', 'A row that is not counted has the moving bar. The card says "Counting"', None)]),
  ('?', 'Are the names read yet?', [
   ('yes', 'They are listed, A to Z', None),
   ('no', 'After a quarter of a second the place of the rows says "Reading the folder" with the moving bar. "Select" is on the card once the folder is known to open', None)])]),
 ('a6', 'Activity: the menu of Filter', 'activity', '6', [
  ('All', 0, 'Presses A on All', 'The menu closes. Every row is shown, with the highlight on the first', 'a1'),
  ('Saves', 0, 'Presses A on Saves', 'The menu closes. The rows about saves and save states are shown: uploaded, downloaded, restored, not synced. The highlight is on the first, and the button is filled and says "Saves"', 'a2'),
  ('Games', 0, 'Presses A on Games', 'The menu closes. The rows about games are shown: downloaded, deleted, not downloaded, and the games folders that were added. The highlight is on the first, and the button is filled and says "Games"', None),
  (None, 0, 'Presses up or down', 'The highlight moves among the three and stops at both ends. It does not leave the menu', None),
  (None, 0, 'Presses B or Y, or taps beside the menu', 'The menu closes and nothing is changed. The highlight is back on the row it was on', 'a1'),
  ('?', 'Has the picked choice any rows?', [
   ('yes', 'The highlight is on the first row', None),
   ('no', 'The one line "No activity", and the highlight stands on nothing', 'a4')]),
  ('?', 'Is Activity left and come back to?', [
   ('while the app stays open', 'The choice is still on, and the button says it', None),
   ('after the app was closed', 'Activity opens on "All", and the button says "Filter"', 'a1')])]),
 ('h13', 'Home: an emulator that is not installed', 'home', '13', [
  ('Gopher64', 0, 'Presses A on the card', 'The app asks whether to hide the card. The card opens no page', 'h15'),
  (None, 0, 'Taps the minus on its corner', 'The same question', 'h15'),
  ('Azahar', 0, 'Presses left, or taps the card at the side', 'That emulator comes to the middle. The minus is gone from the other card', 'h12'),
  (None, 0, 'Presses Select, View, top right', 'The cards as a grid', 'h14'),
  ('?', 'What becomes of its saves?', [
   ('saved in it last', 'That save still reaches the server. One that Android deleted with the emulator goes up from the version the app kept. Only one the app never got to read, or one whose kept version Reset app removed first, is gone', None),
   ('all of them', 'Nothing is deleted, on this device or on the server. No save arrives for it', None)]),
  ('?', 'Is it installed again?', [
   ('yes', 'Its card is as before, by itself, with its history. The saves it is missing come from the server', 'h3'),
   ('no', 'The card stays until it is hidden', None)]),
  ('?', 'Is it only being updated, or a card out?', [
   ('yes', 'It counts as installed. Its card does not say "Not installed"', None)])]),
 ('h14', 'Home: not installed, grid view', 'home', '14', [
  ('Azahar', 0, 'Presses A on the card, or taps the minus', 'The app asks whether to hide the card', 'h15'),
  ('ARMSX2', 0, 'Moves the highlight to another card', 'The minus goes. It is there only while the highlight is on the card', None),
  (None, 0, 'Presses Select, View, top right', 'The same cards as a carousel', 'h13'),
  ('?', 'Is it named anywhere else?', [
   ('"Also in", Search, counts, cards', 'No. Nothing leads to it', None),
   ('Activity', 'Its rows stay and say that it is not installed', 'a1')])]),
 ('h15', 'Home: hide the card?', 'home', '15', [
  ('Cancel', 0, 'Presses A on Cancel, or B', 'The question closes. The card stays. Cancel is highlighted first', 'h14'),
  ('Hide', 0, 'Moves to Hide and presses A', 'The card is gone. Nothing is deleted, on this device or on the server', 'h1'),
  ('?', 'Is the emulator installed again?', [
   ('yes', 'Its card is back by itself', 'h1'),
   ('no', 'The card stays hidden', None)])]),
 ('st13', 'Settings: Disko', 'settings', '13', [
  ('Emulators', 0, 'Presses B, Back', '"Emulators", with the highlight on "Disko"', 'st2'),
  ('Show Disko', 0, 'Presses A on Show Disko', 'The switch flips. Off: Disko does not come up over emulators, and syncing goes on', None),
  ('Right', 0, 'Presses left or right on Side', 'He stands on that side of the screen', None),
  ('Starts as', 0, 'Presses left or right on Starts as', 'He starts as himself or as the strip at the edge, every time an emulator is opened', None),
  ('Size', 0, 'Presses left or right on Size', 'Small, medium or large. The pictures show him in each', None),
  ('Transparency', 0, 'Presses left or right on Transparency', 'Low, medium or high. The pictures show him with each', None),
  ('?', 'Is he moved over an emulator?', [
   ('to the other side', '"Side" changes with it', None),
   ('to the edge, or out from it', 'That holds until the emulator is left. "Starts as" does not change', None)]),
  ('?', 'Does a save need the player?', [
   ('yes', 'That is shown on him, whatever is chosen here', None),
   ('yes, and he is not shown', 'It is a notification', None)])]),
 ('e18', 'An emulator: led to by Also in', 'emulator', '18', [
  (None, 0, 'Presses B, Back', 'The list "Also in" was pressed in, as it was left', 'e2'),
  (None, 0, 'Presses any button in that moment', 'The moment ends at once, and the button does what it always does', None),
  ('?', 'Is the moment over?', [
   ('yes, after about half a second', 'The page is as always, with the highlight on the game', 'e2'),
   ('no', 'The game\'s row is filled with the accent, and everything else is dim', None)]),
  ('?', 'Do more emulators have a save of it?', [
   ('yes', '"Also in" on this page leads to the next one', 'e18'),
   ('no', '"Also in" leads back to the first one', 'e2')])]),
 ('st14', 'Settings: More, no server connected', 'settings', '14', [
  ('Connect', 0, 'Presses A on Sign out', 'The server page opens, with the two ways to a server. Back leads to "More" (Setup, drawing 3.15)', None),
  ('Reset', 0, 'Presses A on Reset app', 'The warning comes up', 'st4'),
  ('Settings', 0, 'Presses B, Back', 'The seven rows, with the highlight on "More"', 'st1'),
  ('?', 'Is a server connected now?', [
   ('yes', 'The row says "Saves, games and earlier saves stay" and has the button "Sign out"', 'st3e'),
   ('no', 'The row stays as it is. No bottom card says it here a second time', None)])]),
 ('st15', 'Settings: Emulators, nothing to unlock', 'settings', '15', [
  ('App storage', 0, 'Presses A on App storage', 'Nothing. The row has no button', None),
  ('Open', 0, 'Presses A on Disko', 'His own page opens, where he is switched on again', 'st13'),
  ('Settings', 0, 'Presses B, Back', 'The seven rows, with the highlight on "Emulators"', 'st1'),
  ('?', 'Is an emulator found that needs it?', [
   ('yes', 'The row says "Locked by Android" with the red lock and Unlock', 'st10'),
   ('no', 'The row stays in its place and says "Not needed"', None)])]),
 ('b10', 'The folder browser: add a games folder', 'browser', '10', [
  ('This device', 0, 'Presses A on a place', 'The place opens. Its folders are listed, each with how many games the app finds in it', None),
  ('SD card', 0, 'Presses A on SD card', 'The place opens', None),
  ('Settings', 0, 'Presses B, Back', '"Games" in Settings. Nothing is changed', 'st3b'),
  ('?', 'Is "Select" pressed in a folder?', [
   ('yes', 'The folder is added to the games folders, and "Games" is shown with its row', 'st5'),
   ('no', 'Nothing is added', None)])]),
 ('e19', 'An emulator: a game that is not supported', 'emulator', '19', [
  ('Shenmue', 0, 'Moves the highlight onto the game', 'Its details say "Not supported". In the place of the saves stands "Saves stay on this device"', None),
  ('Delete', 0, 'Presses right, then A on Delete', 'The warning comes up, as for any game', 'e5'),
  ('Saves stay on this device', 0, 'Moves the highlight toward the line', 'Nothing. The line cannot be pressed', None),
  (None, 0, 'Presses Select, View, top right', 'The same games as a grid', 'e20'),
  ('?', 'Has the game a save the app can sync?', [
   ('yes, or a save state', 'It is a game like any other, with its mark and its saves', 'e2'),
   ('no', '"Not supported" stays', None),
   ('that is not known', 'It says "No save yet"', None)]),
  ('?', 'Is the game missing on the server?', [
   ('yes', 'It says "Missing on server" and cannot be pressed', 'e4'),
   ('no', 'It is as drawn', None)])]),
 ('e20', 'An emulator: not supported, in the grid', 'emulator', '20', [
  ('Shenmue', 0, 'Presses A on the game', 'Its page opens', 'g12'),
  (None, 0, 'Presses Select, View, top right', 'The same games as a list', 'e19'),
  ('?', 'Does the emulator\'s card on Home change?', [
   ('no', 'Its mark is that of the other games. No bottom card and no notification speaks of this one', 'h1')])]),
 ('g13', 'A game: its page, opened from Home', 'game', '13', [
  (None, 0, 'Presses B, Back', 'The page it was opened from, as it was left', None),
  ('ARMSX2', 0, 'Taps the emulator at the right', 'Nothing. It says whose saves these are', None),
  ('Delete', 0, 'Presses A on Delete', 'The warning comes up, over the page', 'e5'),
  ('?', 'What else can be done here?', [('all that the page has', 'It is the one page of this game in this emulator', 'g1')])]),
 ('g12', 'A game: not supported', 'game', '12', [
  ('RetroArch', 0, 'Presses B, Back', 'Back one level, to the emulator as it was left', 'e20'),
  ('Delete', 0, 'Presses A on Delete', 'The warning comes up, as for any game', 'e5'),
  ('Saves stay on this device', 0, 'Moves the highlight toward the line', 'Nothing. The line cannot be pressed. The highlight stays on "Delete"', None),
  ('?', 'Is the game played?', [
   ('yes', 'Its saves stay on this device. Disko says so when he is tapped', None),
   ('no', 'Nothing changes', None)])]),
 ('h16', 'Home: a newer version of the app', 'home', '16', [
  ('Update', 0, 'Presses X, Update', 'The card says "Downloading" with its bar, and has Cancel', None),
  ('RetroArch', 0, 'Goes on without pressing it', 'The card goes. It comes back the next day at the earliest. About has the version meanwhile', 'st16'),
  ('?', 'What becomes of the download?', [
   ('it is whole and genuine', 'A sync on its way ends first. Android installs the version, and asks where it wants an answer. The app is back by itself, with everything it kept', None),
   ('Cancel is pressed', 'The download stops. Nothing of it is kept', None),
   ('no storage, or it broke off', '"Not updated" with the one reason, and Retry', None),
   ('the file is not genuine', '"Not updated", "The file is not genuine". Nothing to press. The file is deleted and never installed', None)]),
  ('?', 'What is answered in Android\'s window?', [
   ('yes', 'The new version is installed', None),
   ('no', 'The card is back as before', None)]),
  ('?', 'Does anything need the player?', [
   ('yes', 'That card comes first', 'h1'),
   ('no', 'The card is as drawn', None)])]),
 ('st17', 'Settings: Help', 'settings', '17', [
  ('Open', 0, 'Presses A on Questions', 'The page of questions opens in the browser. The app itself fetches nothing. Without a connection the browser says so', None),
  ('Share', 0, 'Presses A on Logs', '"Preparing file", with a turning circle in the place of the button', 'st18'),
  ('Settings', 0, 'Presses B, Back', 'The seven rows, with the highlight on "Help"', 'st1'),
  (None, 0, 'Presses LB or RB', 'Nothing. Inside a part there are no tabs. B goes back to the seven rows first', None),
  ('?', 'Is there a browser?', [
   ('yes', 'The page of questions opens', None),
   ('no', '"Questions" says "No browser found". The button stays Open', 'st19')])]),
 ('st18', 'Settings: Help, the file is being made', 'settings', '18', [
  ('Open', 0, 'Presses A on Questions', 'The page of questions opens in the browser. The app itself fetches nothing. Without a connection the browser says so', None),
  ('Settings', 0, 'Presses B, Back', 'The seven rows, with the highlight on "Help"', 'st1'),
  ('?', 'Is the file made?', [
   ('yes', 'It is handed, as one file, to Android\'s own page for sharing. The file begins with a summary and with the saves whose last step was not an arrival', None),
   ('no', '"File not created" with the one reason, and Retry', 'st19')]),
  ('?', 'Back from Android\'s page?', [
   ('yes', 'Help is shown as it was left, with the highlight on "Logs"', 'st17'),
   ('no', 'Android\'s own page stays open', None)])]),
 ('st19', 'Settings: Help, no browser, and a file that could not be made', 'settings', '19', [
  ('Open', 0, 'Presses A on Questions', 'With a browser there, the page of questions opens. Without one the row stays as it is', None),
  ('Retry', 0, 'Presses A on Logs', '"Preparing file", with a turning circle in the place of the button', 'st18'),
  ('Settings', 0, 'Presses B, Back', 'The seven rows, with the highlight on "Help"', 'st1')]),
 ('st16', 'Settings: About, a newer version', 'settings', '16', [
  ('Update', 0, 'Presses A on PixelRelay', 'The new version is fetched. The bottom card shows the download, with Cancel', None),
  ('More', 0, 'Presses B, Back', '"More", with the highlight on "About"', 'st3e'),
  ('?', 'Is it installed?', [
   ('yes', 'The row shows the new version alone', 'st6'),
   ('no', 'The row keeps Update', None)])]),
 ('h17', 'Home: a folder was chosen, no save seen there yet', 'home', '17', [
  ('PPSSPP', 0, 'Presses A on that emulator', 'The emulator opens. Its games say "Not synced · Save once in the game"', 'e2'),
  ('?', 'Is a save made in a game?', [('yes', 'The card has the tick', 'h1'), ('not yet', 'It goes on saying "Save once in the game". Nothing else is asked', None)])]),
 ('p1', 'Any page: a newer save, with Restart', 'bottom-card', '1d', [
  ('Restart', 0, 'Presses X, Restart', 'RetroArch closes, the save is put in place, and it opens again', 'h1'),
  ('?', 'Is the emulator closed by the player?', [('yes', 'The newer save is put in place then, and the card goes', 'h1'), ('no', 'The card stays', None)])]),
 ('p2', 'Any page: a newer save, without Unlock', 'bottom-card', '1i', [
  ('?', 'Can the app reach the emulator again?', [('yes, Unlock is done and it is connected', 'The card has Restart', 'p1'), ('not yet', 'The card asks to close the emulator', None)]),
  ('?', 'Is the emulator closed by the player?', [('yes', 'The newer save is put in place, and the card goes', 'h1'), ('not yet', 'The card stays. There is nothing to press', None)])]),
 ('p3', 'Any page: everything is paused', 'bottom-card', '1j', [
  ('Resume', 0, 'Presses X, Resume', 'The pause ends, and what waits is synced. The card goes', 'h1'),
  ('?', 'Is Resume pressed in the notification?', [('yes', 'The card goes here too', 'h1'), ('no', 'The card stays, on every page', None)])]),
 ('p4', 'Any page: locked after a restart', 'bottom-card', '1k', [
  ('?', 'Was Wi-Fi on once?', [('yes', 'The saves are reached again. The card goes by itself', 'h1'), ('not yet', 'The card stays. There is nothing to press', None)])]),
 ('p5', 'Any page: the SD card is out', 'bottom-card', '1l', [
  ('?', 'Is the SD card back?', [('yes', 'The saves are reached again. The card goes by itself', 'h1'), ('not yet', 'The card stays. There is nothing to press', None)])]),
 ('h18', 'Home: everything is paused', 'home', '18', [
  ('Resume', 0, 'Presses X, Resume', 'The pause ends, and what waits is synced. Every card has its usual mark again, and the bottom card goes', 'h1'),
  ('ARMSX2', 0, 'Presses A on an emulator\'s card', 'The emulator opens. The same bottom card is up there', 'p3'),
  ('?', 'Is an emulator switched off itself?', [('yes', 'Its card goes on saying "Sync off", also after Resume', None), ('no', 'Its card says "Paused"', None)]),
  ('?', 'Does a card answer a press of the player?', [('yes', 'Its card comes first: the game still open, or the update with its bar or its failure. A game download that failed waits below "Paused"', None), ('no', 'The card "Paused" stays', None)])]),
])
