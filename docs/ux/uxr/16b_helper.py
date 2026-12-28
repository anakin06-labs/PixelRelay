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
 ('The bar on every page', [
  ('UX-HELP-41', 'One bar stands at the top of every page, always in the same place and of the same size. It has three parts: on the left where the games come from, in the middle Disko, on the right where they go. A page has no title and no sentence beside it.', 'PR-PROJECT-2.3', ''),
  ('UX-HELP-42', 'The left and the right part have an icon, the kind in small capitals ("This PC", "Handheld" or "Server"), the name (the folder, the handheld, or "RomM"), and under it the size or the free room, as in "D:\\Games", "38 GB" and "RomM", "420 GB free".', 'PR-PROJECT-2.3, PR-PROJECT-2.13', ''),
  ('UX-HELP-43', 'In the middle Disko stands on a dotted line, with one count under it, as in "412 games". He stands at the left before anything is copied, and in the middle when games go both ways.', 'PR-PROJECT-2.6', ''),
  ('UX-HELP-44', 'The part that waits for the player, or that keeps the games from being copied, has its icon and its name in the accent color. What there is to do or to know stands in the place of the name, as in "Pick below", "Connect it" and "Too full", or under it, as in "Pick its folder".', 'PR-PROJECT-2.8, PR-PROJECT-2.13', ''),
 ], []),
 ('Start', [
  ('UX-HELP-07', 'The window opens with nothing chosen: the left part of the bar says "From" and "Pick below", and the right part "To" with a dash.', 'PR-PROJECT-2.7', ''),
  ('UX-HELP-08', 'Under the bar stand three cards, each with its icon, its name and where its games go: "This PC", "to server"; "Handheld", "to server"; "Server", "to handheld". None is marked.', 'PR-PROJECT-2.7', ''),
  ('UX-HELP-09', 'At the foot stands "Server folder" with where it is, as in "C:\\RomM\\library\\roms", and "Change". The helper looks for the folder by itself.', 'PR-PROJECT-2.19', ''),
  ('UX-HELP-10', 'When a handheld with PixelRelay connects while this page is open, its page opens by itself (UX-HELP-20).', 'PR-PROJECT-2.9', ''),
 ], [('helper', '1', 'Start: pick where the games are')]),
 ('The server\'s folder is not found', [
  ('UX-HELP-54', 'When the helper cannot find the server\'s folder, the window opens with a page that asks for it, in the place of the three cards. The right part of the bar says "Not found" with "Pick its folder" under it, and the left part "From" with a dash.', 'PR-PROJECT-2.19', ''),
  ('UX-HELP-55', 'The page has the one button "Choose folder". The first page comes once the folder is chosen.', 'PR-PROJECT-2.19', ''),
 ], [('helper', '15', 'On opening, when the server\'s folder is not found')]),
 ('A folder on the PC, sorted', [
  ('UX-HELP-11', 'After the player has chosen a folder on the PC, the bar goes from that folder to the server, and Disko\'s count says how many games will be copied, as in "412 games".', 'PR-PROJECT-2.3, PR-PROJECT-2.6', ''),
  ('UX-HELP-12', 'Each console has its icon in white on a rounded plate in a color of its own, its name, and how many games were found for it, as in "Game Boy Advance", "118 games". Five stand in a row. With more than ten the page scrolls.', 'PR-PROJECT-2.3', ''),
  ('UX-HELP-13', '"Add folder" at the foot adds another folder of games to the ones that are looked through.', 'PR-PROJECT-2.8', ''),
  ('UX-HELP-14', 'At the foot stand "Back", "Add folder", how many files are to be checked, as in "11 to check", with "Show", and "Copy games". Nothing is copied before "Copy games" is pressed.', 'PR-PROJECT-2.3, PR-PROJECT-2.10', ''),
  ('UX-HELP-15', 'When the games do not fit, the side they go to says "Too full" in the place of its name, with its free room under it. The count has the size as well, as in "412 games · 38 GB", and "Copy games" is dim. This is so on every page from which games are copied.', 'PR-PROJECT-2.13', ''),
 ], [('helper', '2', 'A folder on the PC, sorted by console'), ('helper', '11', 'The games do not fit')]),
 ('The files to check', [
  ('UX-HELP-16', '"Show" opens the list of the files that are not copied as they stand. The bar is the same, with their number in the place of the count, as in "11 to check".', 'PR-PROJECT-2.3', ''),
  ('UX-HELP-17', 'A folder whose console cannot be told has one row: its name, how many files, a few of their names, and a choice that says "Console". One answer is for the whole folder.', 'PR-PROJECT-2.2', ''),
  ('UX-HELP-18', 'A file that stays where it is has a row with its name and its one reason, such as "Damaged" or "Several games in one file". It has nothing to press.', 'PR-PROJECT-2.3', ''),
  ('UX-HELP-19', '"Back" leads to the page with the games by console.', '', ''),
 ], [('helper', '7', '"Show": what is asked, and what stays')]),
 ('No handheld connected', [
  ('UX-HELP-45', 'After "Handheld" or "Server" with no handheld connected, the handheld\'s part of the bar says "Connect it". Two rows say how: "Cable", "Choose File transfer on it", and "Wi-Fi", "Open Use helper in PixelRelay".', 'PR-PROJECT-2.16, PR-SETUP-3.21', ''),
  ('UX-HELP-46', 'The page goes on by itself as soon as a handheld is there.', 'PR-PROJECT-2.16', ''),
  ('UX-HELP-40', 'A handheld whose USB is set to charging only shows Windows none of its storage and counts as not connected: this page says what to choose on it.', 'PR-PROJECT-2.16', ''),
 ], [('helper', '8', 'No handheld connected yet')]),
 ('Several handhelds connected by cable', [
  ('UX-HELP-56', 'With several handhelds connected by cable, the handheld\'s part of the bar says "Pick one". Each has a row with its name and "By cable", and a click on it leads on. The helper picks none by itself.', 'PR-PROJECT-2.16', ''),
 ], [('helper', '12', 'Several handhelds: pick one')]),
 ('A handheld with PixelRelay', [
  ('UX-HELP-20', 'The bar has the handheld with its name and free room on the left and the server on the right. Games go both ways: Disko stands in the middle, the line is in the accent color from end to end, and his count is for both ways together, as in "543 games".', 'PR-PROJECT-2.9', ''),
  ('UX-HELP-21', 'The app has told the helper which games go each way: the consoles the player ticked on the handheld, and the games the server lacks. The helper asks for no folder and no console, and copies nothing else.', 'PR-PROJECT-2.9', ''),
  ('UX-HELP-22', 'Two rows, as in "Nova to server" and "Server to Nova", each say how many games and how much, as in "235 games · 6.1 GB". Both are ticked to start with, and a tick can be taken off. Both ways go in one run.', 'PR-PROJECT-2.9', ''),
  ('UX-HELP-23', '"Copy games" is also the permission for the handheld that the window names, and for no other.', 'PR-PROJECT-2.10', ''),
  ('UX-HELP-24', 'Over Wi-Fi the two find each other, whichever is opened first. Windows asks once whether the helper may use the network. When the answer was no, and when the helper is open on another PC than the server\'s, no handheld reaches it over Wi-Fi.', 'PR-SETUP-3.21', ''),
  ('UX-HELP-25', 'By cable, in Android\'s "File transfer" mode, a handheld with PixelRelay is filled in the same way.', 'PR-PROJECT-2.16', ''),
 ], [('helper', '3', 'A handheld with PixelRelay: everything is filled in')]),
 ('A handheld without PixelRelay, by cable', [
  ('UX-HELP-26', 'A handheld without PixelRelay is reached by cable, in Android\'s "File transfer" mode. Its part of the bar has its name, as in "Pocket Duo", with "Pick its folder" under it. It is on the left when its games go to the server, and on the right when the server\'s games go to it.', 'PR-PROJECT-2.16', ''),
  ('UX-HELP-27', 'The page has the one button "Choose folder". The helper does not guess the folder. "Copy games" is dim until one is chosen.', 'PR-PROJECT-2.16', ''),
  ('UX-HELP-57', 'When its games go to the server and the folder is chosen, they stand there by console as those of a folder on the PC do (UX-HELP-12), with the files to check behind "Show".', 'PR-PROJECT-2.3, PR-PROJECT-2.16', ''),
  ('UX-HELP-58', 'At the foot of that page stand "Back", "Change folder", which chooses another folder on the handheld, the files to check with "Show", and "Copy games".', 'PR-PROJECT-2.10, PR-PROJECT-2.16', ''),
 ], [('helper', '4', 'Its games folder, on the way to the server'), ('helper', '13', 'Its games folder, on the way from the server'), ('helper', '14', 'Its games, by console')]),
 ('From the server to a handheld without PixelRelay', [
  ('UX-HELP-47', 'Once the handheld\'s folder is chosen, the server\'s consoles stand there, each with a tick box on the corner of its plate, its name and the number of its games. None is ticked to start with, and only whole consoles can be ticked. One that is not ticked is paler.', 'PR-PROJECT-2.18', ''),
  ('UX-HELP-48', 'Disko\'s count is what is ticked, with its size, as in "217 games · 4.9 GB". "Copy games" is dim while nothing is ticked, and when it does not fit.', 'PR-PROJECT-2.18, PR-PROJECT-2.13', ''),
  ('UX-HELP-49', 'At the foot stand "Back", "Change folder", which chooses another folder on the handheld, and "Copy games". Games that are on the handheld already are passed over.', 'PR-PROJECT-2.18, PR-PROJECT-2.6', ''),
 ], [('helper', '9', 'From the server to a handheld: tick the consoles')]),
 ('Copying', [
  ('UX-HELP-28', 'Disko carries a parcel along the line. He is as far along it as the games are, and the way behind him is in the accent color. Under him stands the count, as in "173 of 412". There is no other bar for the progress.', 'PR-PROJECT-2.7', ''),
  ('UX-HELP-29', 'The consoles stand as on the page before, in gray. Each gets its color with its first game, and while its games are copied it says how many, as in "55 of 74".', 'PR-PROJECT-2.7', ''),
  ('UX-HELP-30', 'At the foot stand the name of the game that is being copied and "Stop".', 'PR-PROJECT-2.15', ''),
  ('UX-HELP-31', 'After "Stop" Disko stands still without his parcel, and the count says how many were copied, as in "Stopped · 88 of 412". The consoles stay as they were at that moment. At the foot stand "Back" and "Copy games", which goes on with what is left. The games that arrived whole stay.', 'PR-PROJECT-2.15', ''),
  ('UX-HELP-32', 'The window shows no time.', 'PR-SETUP-3.7', ''),
 ], [('helper', '5', 'Games are being copied'), ('helper', '10', 'Stopped halfway')]),
 ('Done', [
  ('UX-HELP-33', 'Disko has arrived at the right end of the line, and the count says what was copied, as in "412 copied". Where the games are is said by the right part of the bar. Every console stands in its color with its games.', 'PR-PROJECT-2.7', ''),
  ('UX-HELP-34', '"Copy more" leads to the first page. "Close" closes the window.', 'PR-PROJECT-2.7', ''),
 ], [('helper', '6', 'Done')]),
 ('Mouse and keyboard', [
  ('UX-HELP-50', 'The window is used with the mouse and the keyboard. It answers to no controller and shows no button letters.', 'PR-PROJECT-2.17', ''),
  ('UX-HELP-51', 'Nothing is marked when a page opens. A card, a console with a tick box, a row with a tick or a button gets lighter while the pointer is on it, and the whole of it can be clicked, not only its box.', 'PR-PROJECT-2.17', ''),
  ('UX-HELP-52', 'Tab and Shift+Tab go from one thing to the next, Space presses it or changes its tick, Enter presses the main button, and Esc is "Back". While games are copied Esc does nothing.', 'PR-PROJECT-2.17', ''),
  ('UX-HELP-53', 'A thin frame shows where the keyboard is only after Tab was pressed. It goes with the next click.', 'PR-PROJECT-2.17', ''),
 ], []),
 ('The look of the window', [
  ('UX-HELP-35', 'The window has the look of the app\'s dark theme: a dark page with the accent\'s glow from its top edge, rounded cards and buttons, and orange as the accent. Orange is only the main button, a tick, what waits for the player, and the line in the bar: behind Disko while games are copied, and from end to end when they go both ways. The figures do not show the dark page and the glow.', 'PR-SCREEN-6.2', ''),
  ('UX-HELP-36', 'All text is in Roboto, which the program carries with its license beside it. The icons are the app\'s own, or drawn as they are. Only Disko and the program\'s own picture in its title line are pixel graphics.', 'PR-SCREEN-6.2', ''),
  ('UX-HELP-37', 'The window is 784 wide and 560 high, and the margin is 36 at both sides. The bar stands from 52 to 164, its left and right part 224 wide each. What a page holds begins at 208, and the buttons stand 28 above the lower edge.', 'PR-SCREEN-6.1', ''),
  ('UX-HELP-38', 'A name in the bar and on a card is 20, the small capitals in the bar 13, the line with the program\'s name 14, and all other text 16. The plate of a console is 60 by 60.', 'PR-SCREEN-6.1', ''),
  ('UX-HELP-39', 'A button is 48 high and a small one 36. The button that goes on is filled with the accent and stands at the right. A button has at most two words.', 'PR-SCREEN-4.2', ''),
 ], []),
]),
]
