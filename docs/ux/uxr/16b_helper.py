# UXR chapter. Same form as 01_all.py.
CHAPTERS = [
('uxr-helper', 'PixelRelay Helper, on the PC', [('Setup', 'setup')], [
 ('What it is', [
  ('UX-HELP-01', 'PixelRelay Helper is a small program for a Windows PC, with one window. It is opened, used and closed. It remembers nothing: no settings and no list of handhelds.', 'PR-PROJECT-2.7', ''),
  ('UX-HELP-02', 'It has three jobs: games on this PC to the server, games on a handheld to the server, and games on the server to a handheld.', 'PR-PROJECT-2.7', ''),
  ('UX-HELP-03', 'It works without PixelRelay. With PixelRelay on the handheld everything is filled in by itself.', 'PR-PROJECT-2.8, PR-PROJECT-2.9', ''),
  ('UX-HELP-04', 'It always copies. The files in the player\'s folders stay where they are, and nothing on the server or on a handheld is replaced or deleted. A game that is there already is passed over.', 'PR-PROJECT-2.5, PR-PROJECT-2.6', ''),
  ('UX-HELP-05', 'It tells the console of a game by what is in the file. What it cannot tell it asks, once for each folder.', 'PR-PROJECT-2.1, PR-PROJECT-2.2', ''),
  ('UX-HELP-06', 'On a handheld a game goes into the folder the handheld has for its console, whatever its name: a folder "GBA" stays "GBA".', 'PR-PROJECT-2.11', ''),
 ], []),
 ('Start', [
  ('UX-HELP-07', 'The window opens with the heading "Where are your games?" and the line "Copies them into the right folders. Your files stay where they are."', 'PR-PROJECT-2.7', ''),
  ('UX-HELP-08', 'Under it stand three cards, each with its picture, its name and what it does: "This PC", "Copy to server"; "Handheld", "Copy to server"; "Server", "Copy to handheld". The first is marked to start with.', 'PR-PROJECT-2.7', ''),
  ('UX-HELP-09', 'At the foot stands "Server folder" with where it is, as in "C:\\RomM\\library\\roms", and "Change". The helper finds the folder by itself.', 'PR-PROJECT-2.8', ''),
  ('UX-HELP-10', 'When a handheld with PixelRelay connects while this page is open, its page opens by itself (UX-HELP-20).', 'PR-PROJECT-2.9', ''),
 ], [('helper', '1', 'Start: where are your games?')]),
 ('Your folder, sorted', [
  ('UX-HELP-11', 'After the player has chosen a folder on the PC, the heading says how many games were found, as in "412 games found". Under it stand the folder with its size and "Add folder", an arrow, and the server with its free room.', 'PR-PROJECT-2.3, PR-PROJECT-2.6', ''),
  ('UX-HELP-12', 'Each console has its small pixel picture in a color of its own, its name, and how many games were found for it, as in "Game Boy Advance", "118 games". Five stand in a row. With more than ten the page scrolls.', 'PR-PROJECT-2.3', ''),
  ('UX-HELP-13', '"Add folder" adds another folder of games to the ones that are looked through.', 'PR-PROJECT-2.8', ''),
  ('UX-HELP-14', 'At the foot stand "Back", how many files need a look, as in "11 files need a look", with "Show", and "Copy games". Nothing is copied before "Copy games" is pressed.', 'PR-PROJECT-2.3, PR-PROJECT-2.10', ''),
  ('UX-HELP-15', 'When the games do not fit, that is said where the free room stands, and "Copy games" is dim.', 'PR-PROJECT-2.13', ''),
 ], [('helper', '2', 'A folder on the PC, sorted by console')]),
 ('The files that need a look', [
  ('UX-HELP-16', '"Show" opens the page with the heading, as in "11 files need a look", and the line "They stay where they are until you decide."', 'PR-PROJECT-2.3', ''),
  ('UX-HELP-17', 'A folder whose console cannot be told has one row: its name, how many files, a few of their names, and a choice that says "Which console?". One answer is for the whole folder.', 'PR-PROJECT-2.2', ''),
  ('UX-HELP-18', 'A file that stays where it is has a row with its name and its one reason, such as "Damaged" or "Several games in one file". It has nothing to press.', 'PR-PROJECT-2.3', ''),
  ('UX-HELP-19', '"Back" leads to the sorted folder.', '', ''),
 ], [('helper', '7', '"Show": what is asked, and what stays')]),
 ('A handheld with PixelRelay', [
  ('UX-HELP-20', 'The heading names the handheld, as in "Nova is connected". Under it stand the handheld and the server, each with its free room, and an arrow that points both ways.', 'PR-PROJECT-2.9', ''),
  ('UX-HELP-21', 'The app has told the helper which games go each way: the consoles the player ticked on the handheld, and the games the server lacks. The helper asks for no folder and copies nothing else.', 'PR-PROJECT-2.9', ''),
  ('UX-HELP-22', 'Two rows, "To server" and "To" with the handheld\'s name, each say how many games and how much, as in "235 games · 6.1 GB". Both are ticked to start with, and a tick can be taken off. Both directions go in one run.', 'PR-PROJECT-2.9', ''),
  ('UX-HELP-23', '"Copy games" is also the permission for the handheld that the window names, and for no other.', 'PR-PROJECT-2.10', ''),
  ('UX-HELP-24', 'Over Wi-Fi the two find each other, whichever is opened first. Windows asks once whether the helper may use the network. When the answer was no, and when the helper is open on another PC than the server\'s, no handheld reaches it over Wi-Fi.', 'PR-SETUP-3.21', ''),
  ('UX-HELP-25', 'By cable, in Android\'s "File transfer" mode, a handheld with PixelRelay is filled in the same way.', 'PR-PROJECT-2.16', ''),
 ], [('helper', '3', 'A handheld with PixelRelay: everything is filled in')]),
 ('A handheld without PixelRelay, by cable', [
  ('UX-HELP-26', 'A handheld without PixelRelay is reached by cable, in Android\'s "File transfer" mode. The heading names it, as in "Pocket Duo is connected", and "By cable" stands under its name.', 'PR-PROJECT-2.16', ''),
  ('UX-HELP-27', 'The page asks "Which folder are its games in?" with "Choose folder". The helper does not guess the folder. "Copy games" is dim until one is chosen.', 'PR-PROJECT-2.16', ''),
  ('UX-HELP-40', 'While the handheld\'s USB is set to charging only, Windows shows none of its storage. The page then says "Choose File transfer on it" in the place of the question, and there is no "Choose folder". Once it is chosen, the question is there.', 'PR-PROJECT-2.16', ''),
 ], [('helper', '4a', 'A handheld without PixelRelay'), ('helper', '4b', 'Its USB is set to charging only')]),
 ('Copying', [
  ('UX-HELP-28', 'Disko carries a parcel. Beside him stand the count, as in "88 of 412 games", and the game that is being copied.', 'PR-PROJECT-2.7', ''),
  ('UX-HELP-29', 'The consoles stand as on the page before, in gray. Each gets its color with its first game, and while its games are copied it says how many, as in "88 of 118".', 'PR-PROJECT-2.7', ''),
  ('UX-HELP-30', 'At the foot stand the bar and "Stop", and nothing else.', 'PR-PROJECT-2.15', ''),
  ('UX-HELP-31', 'After "Stop" the window says how many were copied, as in "Stopped · 88 of 412". The games that arrived whole stay, and "Copy games" goes on with what is left.', 'PR-PROJECT-2.15', ''),
  ('UX-HELP-32', 'The window shows no time.', 'PR-SETUP-3.7', ''),
 ], [('helper', '5', 'Games are being copied')]),
 ('Done', [
  ('UX-HELP-33', 'Disko cheers. The heading says where the games are: "All on your server", or "All on" with the handheld\'s name, as in "All on Nova". When games went both ways it is "All copied". Under it stands the count, as in "412 games, each in its folder". Every console stands in its color with its games.', 'PR-PROJECT-2.7', ''),
  ('UX-HELP-34', '"Copy more" leads to the first page. "Close" closes the window.', 'PR-PROJECT-2.7', ''),
 ], [('helper', '6', 'Done')]),
 ('The look of the window', [
  ('UX-HELP-35', 'The window has the look of the app\'s dark theme: a dark page with the accent\'s glow from its top edge, rounded cards and buttons, and orange as the accent. The figures do not show the dark page and the glow.', 'PR-SCREEN-6.2', ''),
  ('UX-HELP-36', 'All text is in Roboto, which the program carries with its license beside it. The app\'s pixel pictures stand for the consoles, the PC, the handheld, the server and Disko.', 'PR-SCREEN-6.2', ''),
  ('UX-HELP-37', 'The window is 784 wide and 560 high. The margin is 36 at both sides, and what a page holds begins at 192 from the top.', 'PR-SCREEN-6.1', ''),
  ('UX-HELP-38', 'The heading is 32 high, a name 20, and all other text 16. Only the line at the top with the program\'s name is 14.', 'PR-SCREEN-6.1', ''),
  ('UX-HELP-39', 'A button is 48 high and a small one 36. The button that goes on is filled with the accent and stands at the right. A button has at most two words.', 'PR-SCREEN-4.2', ''),
 ], []),
]),
]
