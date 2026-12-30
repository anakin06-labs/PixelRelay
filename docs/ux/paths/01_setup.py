# Flow sheets for setup.
# SET = (title, [(key, title, section file, drawing number, [paths])])
# A press:    (ring text, which match, what the player does, what follows, key of the next sheet or None)
# A decision: ('?', 'Short question?', [(answer, what follows, key of the next sheet or None), ...])
NAME = 'setup'
SET = ('Setup', [
 ('s1', 'Welcome', 'setup', '1', [
  ('Start', 0, 'Presses Start', 'Access opens', 's2.1')]),
 ('s2.1', 'Access', 'setup', '2.1', [
  ('Allow', 0, 'Presses Allow on a row', 'Android\'s own screen opens. Back in the app the row has its tick and the highlight is on the next open row', None),
  ('?', 'Files and Background allowed?', [('yes', 'Next lights up', None), ('no', 'Next stays dim', None)]),
  ('Next', 0, 'Presses Next', 'The server step opens', 's3.1'),
  ('Back', 0, 'Presses Back', 'Welcome', 's1')]),
 ('s2.2', 'Access, on the nearly square screen', 'setup', '2.2', [
  ('Allow', 0, 'Presses Allow on a row', 'Android\'s own screen opens. Back in the app the row has its tick and the highlight is on the next open row', None),
  ('?', 'Files and Background allowed?', [('yes', 'Next lights up', None), ('no', 'Next stays dim', None)]),
  ('Next', 0, 'Presses Next', 'The server step opens', 's3.1'),
  ('Back', 0, 'Presses Back', 'Welcome', 's1')]),
 ('s3.1', 'Server: searching', 'setup', '3.1', [
  ('?', 'Server found on the network?', [('yes', 'It is shown on top, with Connect', 's3.2a'), ('several', 'Each has a row of its own with its own Connect, the newest first', 's3.11'), ('one with no account yet', 'Its row says "Make your account on the PC" and has no button', 's3.12'), ('not yet', 'The page goes on searching for as long as it is open. A server that is switched on now is found. The highlight is on "I HAVE A SERVER"', None)]),
  ('?', 'Is Wi-Fi on?', [('yes', 'The page searches', None), ('no', 'The strip says "Turn Wi-Fi on"', 's3.19')]),
  ('Type', 0, 'Presses Type', 'One field for the address stands in place of the two cards, the on-screen keyboard opens, and the main button is Connect', 's3.8'),
  ('Set up', 0, 'Presses Set up', 'The two steps that are done on the PC', 's3.5'),
  ('Back', 0, 'Presses Back', 'Access', 's2.1')]),
 ('s3.2a', 'Server: found', 'setup', '3.2a', [
  ('Connect', 0, 'Presses Connect', 'The app asks the server for a code and shows it', 's3.2b'),
  ('Type', 0, 'Presses Type', 'The field for the address, with the keyboard', 's3.8'),
  ('Set up', 0, 'Presses Set up', 'The two steps that are done on the PC', 's3.5'),
  ('Back', 0, 'Presses Back', 'Access', 's2.1')]),
 ('s3.2b', 'Server: approve this code', 'setup', '3.2b', [
  ('Open here', 0, 'Presses Open here', 'RomM\'s own page opens in the browser of this handheld, with the code filled in. The player signs in and approves', None),
  (None, 0, 'Scans the QR code with a phone on the same Wi-Fi', 'RomM\'s page opens on the phone, with the code filled in. The player signs in and approves there', None),
  ('?', 'Code approved?', [('yes', 'The row says Connected and Next lights up', 's3.2c'), ('refused, or run out', 'The card says "Code refused" or "Code expired" and its button is "Try again"', 's3.13'), ('not yet', 'The strip goes on saying "Waiting for approval"', None)]),
  ('?', 'Does the server answer?', [('yes', 'The page goes on waiting for the approval', None), ('no', '"Connection to the server lost." stands under the strip, as the last line', 's3.18')]),
  ('Back', 0, 'Presses Back', 'The page it was opened from: this one, or "I need a server"', 's3.1')]),
 ('s3.2c', 'Server: connected', 'setup', '3.2c', [
  ('Next', 0, 'Presses Next', 'Games folder opens, and the handheld is searched', 's4.32')]),
 ('s3.5', 'I need a server: the two steps', 'setup', '3.5', [
  ('?', 'New server on the network?', [('yes', 'The strip says "Server found" and Continue lights up', 's3.6'), ('yes, with no account yet', 'The strip says "Account required"', 's3.16'), ('not yet', 'The page stays as it is. Continue stays dim', None)]),
  ('?', 'Is Wi-Fi on?', [('yes', 'The page waits for the server', None), ('no', 'The strip says "Turn Wi-Fi on"', 's3.20')]),
  ('Back', 0, 'Presses Back', 'The first server page', 's3.1')]),
 ('s3.16', 'I need a server: a server with no account yet', 'setup', '3.16', [
  ('?', 'Account made on the PC?', [('yes', 'The strip says "Server found" and Continue lights up', 's3.6'), ('not yet', 'The page stays as it is. Continue stays dim', None)]),
  ('Back', 0, 'Presses Back', 'The first server page', 's3.1')]),
 ('s3.6', 'I need a server: server found', 'setup', '3.6', [
  ('Continue', 0, 'Presses Continue', 'The app connects to that server: it asks for a code and shows it', 's3.2b'),
  ('?', 'More than one server there?', [('no', 'Continue leads to the code', 's3.2b'), ('yes', 'Continue leads to the first server page, where the player chooses', 's3.11')]),
  ('Back', 0, 'Presses Back', 'The first server page, with the new server in a row of its own', 's3.2a')]),
 ('s3.8', 'Server: typing the address', 'setup', '3.8', [
  ('Connect', 0, 'Presses Connect', 'The app asks at that address', None),
  ('?', 'Server at that address?', [('yes', 'The app asks it for a code and shows it', 's3.2b'), ('nothing answers', '"Server not found" stands under the field', 's3.9')]),
  ('?', 'Is the keyboard closed?', [('yes, with an address typed', 'The field keeps what was typed, and Connect has the highlight', 's3.17'), ('yes, with nothing typed', 'The two cards are back', 's3.1')]),
  ('Back', 0, 'Presses Back', 'The keyboard closes, and what was typed stays', 's3.17')]),
 ('s3.17', 'Server: the address is typed', 'setup', '3.17', [
  ('192.0.2.10:8080', 0, 'Presses the address', 'The keyboard opens again, with the address in the field', 's3.8'),
  ('Connect', 0, 'Presses Connect', 'The app asks at that address', None),
  ('?', 'Server at that address?', [('yes', 'The app asks it for a code and shows it', 's3.2b'), ('nothing answers', '"Server not found" stands under the field', 's3.9')]),
  ('Back', 0, 'Presses Back', 'The two cards are back. "Type" brings the address again', 's3.1')]),
 ('s3.9', 'Server: nothing answers at the address', 'setup', '3.9', [
  ('Connect', 0, 'Presses Connect, with the address changed', 'The app asks at that address', None),
  ('?', 'Server at that address?', [('yes', 'The app asks it for a code and shows it', 's3.2b'), ('nothing answers', 'The page stays as it is', None)]),
  ('Back', 0, 'Presses Back', 'The keyboard closes, and what was typed stays', 's3.17')]),
 ('s3.11', 'Server: several servers found', 'setup', '3.11', [
  ('Connect', 0, 'Presses Connect, on the first row', 'The app asks that server for a code and shows it', 's3.2b'),
  ('Connect', 1, 'Presses Connect, on the second row', 'The app asks that server for a code and shows it', 's3.2b'),
  ('Type', 0, 'Presses Type', 'The field for the address, with the keyboard', 's3.8'),
  ('Set up', 0, 'Presses Set up', 'The two steps that are done on the PC', 's3.5'),
  ('Back', 0, 'Presses Back', 'Access', 's2.1')]),
 ('s3.12', 'Server: a new server with no account yet', 'setup', '3.12', [
  ('?', 'Account made on the PC?', [('yes', 'The row has Connect and the highlight moves to it', 's3.2a'), ('not yet', 'The row says "Make your account on the PC" and has no button', None)]),
  ('Type', 0, 'Presses Type', 'The field for the address, with the keyboard', 's3.8'),
  ('Set up', 0, 'Presses Set up', 'The two steps that are done on the PC', 's3.5'),
  ('Back', 0, 'Presses Back', 'Access', 's2.1')]),
 ('s3.18', 'Server: the connection is lost while the code waits', 'setup', '3.18', [
  ('Open here', 0, 'Presses Open here', 'RomM\'s page opens in the browser, once the server answers', None),
  ('?', 'Does the server answer again?', [('yes', 'The line goes, and the page waits for the approval', 's3.2b'), ('not yet', 'The code stays, and the app goes on asking by itself', None)]),
  ('Back', 0, 'Presses Back', 'The page it was opened from: the first one, or "I need a server"', 's3.1')]),
 ('s3.19', 'Server: Wi-Fi is off', 'setup', '3.19', [
  ('?', 'Is Wi-Fi on now?', [('yes', 'The search goes on by itself', 's3.1'), ('not yet', 'The strip goes on saying "Turn Wi-Fi on"', None)]),
  ('Type', 0, 'Presses Type', 'The field for the address, with the keyboard', 's3.8'),
  ('Set up', 0, 'Presses Set up', 'The two steps that are done on the PC', 's3.20'),
  ('Back', 0, 'Presses Back', 'Access', 's2.1')]),
 ('s3.20', 'I need a server: Wi-Fi is off', 'setup', '3.20', [
  ('?', 'Is Wi-Fi on now?', [('yes', 'The page waits for the server', 's3.5'), ('not yet', 'The strip goes on saying "Turn Wi-Fi on". Continue stays dim', None)]),
  ('Back', 0, 'Presses Back', 'The first server page', 's3.19')]),
 ('s3.13', 'Server: the code is refused', 'setup', '3.13', [
  ('Try again', 0, 'Presses Try again', 'The app asks the server for a new code and shows it, with Open here and a new QR code', 's3.2b'),
  ('Back', 0, 'Presses Back', 'The first page of the step', 's3.1')]),
 ('s4.32', 'Games folder: searching', 'setup', '4.32', [
  ('?', 'What was found?', [('one folder', 'It is ticked already', 's4.31'), ('several', 'Each has a row, and none is ticked', 's4.29'), ('none', 'The page says "No games folder found"', 's4.33'), ('one was picked before', 'The tick stays on it', 's4.30')]),
  ('?', 'Is it the first search?', [('yes', 'The page has no rows yet, and Next is dim', None), ('no', 'The rows and the tick stay, and Next stays as it was', None)]),
  ('Next', 0, 'Presses Next', 'Set up game library, which reads the games in that folder', 's4.1'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.31', 'Games folder: only one found', 'setup', '4.31', [
  ('Next', 0, 'Presses Next', 'Set up game library, which reads the games in that folder', 's4.1'),
  ('Browse', 0, 'Presses Browse', 'The folder browser opens on the storages. Select there leads back here, with that folder ticked', None),
  ('Rescan', 0, 'Presses Rescan', 'This handheld is searched again', 's4.32'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.29', 'Games folder: several found', 'setup', '4.29', [
  ('Select', 0, 'Presses A on the first folder', 'It is picked: the tick stands in the place of Select', 's4.30'),
  ('Select', 1, 'Presses A on the second folder', 'It is picked', 's4.30'),
  ('Select', 2, 'Presses A on the third folder', 'It is picked', 's4.30'),
  ('Browse', 0, 'Presses Browse', 'The folder browser opens on the storages. Select there leads back here, with that folder ticked', None),
  ('Rescan', 0, 'Presses Rescan', 'This handheld is searched again', 's4.32'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.30', 'Games folder: one is picked', 'setup', '4.30', [
  ('Next', 0, 'Presses Next', 'Set up game library, which reads the games in that folder', 's4.1'),
  ('Select', 0, 'Presses A on another folder', 'The tick moves there', None),
  ('Browse', 0, 'Presses Browse', 'The folder browser opens on the storages. Select there leads back here, with that folder ticked', None),
  ('Rescan', 0, 'Presses Rescan', 'This handheld is searched again', 's4.32'),
  ('?', 'What was picked in Browse?', [('the games folder', 'Its row has the tick', None), ('a folder above it', 'The games folder inside is taken, and its row shows that path', None), ('a folder with several inside', 'All of them are listed, and none is ticked', 's4.29'), ('the folder of one console', 'The folder above it is taken, and its row shows that path', None)]),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.33', 'Games folder: none found', 'setup', '4.33', [
  ('Browse', 0, 'Presses Browse', 'The folder browser opens on the storages. Select there leads back here, with that folder ticked', None),
  ('Rescan', 0, 'Presses Rescan', 'This handheld is searched again', 's4.32'),
  ('Skip', 0, 'Presses Skip', 'Set up game library, which offers to make a folder', 's4.10'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.1', 'Set up game library: reading', 'setup', '4.1', [
  ('?', 'Is a games folder picked?', [('yes', 'The page compares the games with the server', 's4.3'), ('no, it was skipped', 'The page looks at the server alone, then offers Create folder', 's4.10'), ('a console not known', 'That folder asks, with Choose', 's4.2')])]),
 ('s4.2', 'Set up game library: a console is not known', 'setup', '4.2', [
  ('Choose', 0, 'Presses Choose', 'A list of consoles opens, and one press answers it', None),
  ('Change', 0, 'Presses Change', 'Games folder opens. With another folder picked, the page reads it', 's4.30'),
  ('Next', 0, 'Presses Next', 'The page goes on. Those games are left out until the console is chosen', 's4.3')]),
 ('s4.3', 'Set up game library: comparing', 'setup', '4.3', [
  ('?', 'Comparing done?', [('yes', 'The consoles on the server stand as tiles under the first of two tabs', 's4.5'), ('yes, and the server has no games', 'The place of the tiles says "No games on your server yet", and the highlight is on Use helper', 's4.11'), ('yes, and every game is in both places', 'Every tile has its green tick, the other tab says "None", and the highlight is on Next', 's4.18'), ('server not reached', 'The strip says "Server not reached" and carries Retry. Next goes on without the comparison', 's4.4')])]),
 ('s4.4', 'Set up game library: server not reached', 'setup', '4.4', [
  ('Retry', 0, 'Presses Retry', 'The page compares again', 's4.3'),
  ('Next', 0, 'Presses Next', 'Appearance. Nothing is compared and nothing is downloaded', 's5'),
  ('Back', 0, 'Presses Back', 'Games folder, with the pick ticked', 's4.30'),
  ('?', 'Does the server answer again?', [('yes', 'The page compares by itself', 's4.3'), ('not yet', 'The strip goes on saying "Server not reached"', None)])]),
 ('s4.5', 'Set up game library: the consoles', 'setup', '4.5', [
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens. Which way games go is chosen on the PC', 's4.14'),
  ('Skip', 0, 'Presses Skip', 'Appearance. Nothing is downloaded and nothing is moved', 's5'),
  ('Game Boy Advance', 0, 'Presses A on a console', 'Its tile is ticked, and Download stands where Use helper was', 's4.6'),
  ('Only on device', 0, 'Presses RB, wherever the highlight is, or taps the tab', 'The other tab opens', 's4.28'),
  ('?', 'Do new games come to the server?', [('yes', 'They come onto the page by themselves', None), ('no', 'The page stays as it is', None)]),
  ('Back', 0, 'Presses Back', 'Games folder, with the pick ticked', 's4.30')]),
 ('s4.28', 'Set up game library: only on device', 'setup', '4.28', [
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens. Which way games go is chosen on the PC', 's4.14'),
  ('Skip', 0, 'Presses Skip', 'Appearance. Nothing is downloaded and nothing is moved', 's5'),
  ('On server', 0, 'Presses LB, wherever the highlight is, or taps the tab', 'The first tab is open again', 's4.5'),
  ('Game Boy Advance', 0, 'Presses A on a console', 'Its games that the server lacks, by name. Nothing is ticked there', 's4.12'),
  ('?', 'Is something on its way?', [('yes', 'Next stands there with the accent, and Use helper beside it as a plain button', None), ('no', 'Skip and Use helper', None)]),
  ('Back', 0, 'Presses Back', 'Games folder, with the pick ticked', 's4.30')]),
 ('s4.6', 'Set up game library: consoles ticked', 'setup', '4.6', [
  ('Nintendo DS', 0, 'Presses A on a ticked console', 'Its tick is taken away. With nothing ticked Use helper stands there again', None),
  ('PlayStation', 0, 'Presses A on another console', 'It is ticked too, and the storage adds it up', None),
  ('?', 'Room for what is ticked?', [('yes', 'Download is lit', None), ('no', 'The storage says "Not enough storage", and Download is dim', 's4.7')]),
  ('Download', 0, 'Presses Download', 'The games of the ticked consoles are fetched in the app, over the network. Each tile fills as its games arrive', 's4.8'),
  ('Skip', 0, 'Presses Skip', 'Appearance. Nothing is downloaded and nothing is moved', 's5'),
  ('Back', 0, 'Presses Back', 'Games folder, with the pick ticked', 's4.30')]),
 ('s4.7', 'Set up game library: not enough storage', 'setup', '4.7', [
  ('PlayStation 2', 0, 'Presses A on a ticked console', 'Its tick is taken away. When the rest fits, the room is stated again and Download is lit', 's4.6'),
  ('Skip', 0, 'Presses Skip', 'Appearance. Nothing is downloaded and nothing is moved', 's5'),
  ('Back', 0, 'Presses Back', 'Games folder. A folder with more room can be picked there', 's4.30')]),
 ('s4.8', 'Set up game library: downloading', 'setup', '4.8', [
  ('Game Boy Advance', 0, 'Presses A on a console that is downloading', 'Its downloads stop, and its tick is gone. The other consoles go on', None),
  ('?', 'Every game of a console arrived?', [('yes', 'Its tile turns green, with its tick, and cannot be pressed', 's4.9'), ('not yet', 'The tile says how many have arrived, as in "88 of 212 games", and fills', None)]),
  ('Use helper', 0, 'Presses Use helper', 'The helper\'s page opens, for more games. What is on its way goes on', 's4.14'),
  ('Next', 0, 'Presses Next', 'Appearance. The downloads go on', 's5'),
  ('Back', 0, 'Presses Back', 'Games folder. The downloads go on', 's4.30')]),
 ('s4.9', 'Set up game library: a console has arrived', 'setup', '4.9', [
  ('Game Boy Advance', 0, 'Presses A on the green tile', 'Nothing happens. It cannot be pressed', None),
  ('Nintendo DS', 0, 'Presses A on the console that is still downloading', 'Its downloads stop, and its tick is gone', None),
  ('Use helper', 0, 'Presses Use helper', 'The helper\'s page opens, for more games. What is on its way goes on', 's4.14'),
  ('Next', 0, 'Presses Next', 'Appearance. The downloads go on', 's5'),
  ('Back', 0, 'Presses Back', 'Games folder. The downloads go on', 's4.30')]),
 ('s4.10', 'Set up game library: no games folder', 'setup', '4.10', [
  ('Create folder', 0, 'Presses Create folder', 'A folder named ROMs is made on the SD card, or on internal storage when there is no card. The storage and the room there stand in its place, and the tiles can be ticked', 's4.5'),
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens', 's4.14'),
  ('Skip', 0, 'Presses Skip', 'Appearance. No folder is made and nothing is downloaded', 's5'),
  ('Back', 0, 'Presses Back', 'Games folder, where none was found', 's4.33')]),
 ('s4.11', 'Set up game library: a server with no games', 'setup', '4.11', [
  ('?', 'Has this handheld games to bring?', [('no', 'The page has no tabs', None), ('yes', 'The two tabs stand as always, and the first says that the server has none', None)]),
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens. Games on the PC are chosen there', 's4.14'),
  ('?', 'Do new games come to the server?', [('yes', 'Their consoles stand there as tiles, by themselves', 's4.5'), ('not yet', 'The page stays as it is', None)]),
  ('Skip', 0, 'Presses Skip', 'Appearance. Nothing is copied', 's5'),
  ('Back', 0, 'Presses Back', 'Games folder, with the pick ticked', 's4.30')]),
 ('s4.12', 'Set up game library: the games of a console missing on the server', 'setup', '4.12', [
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens. Which way games go is chosen on the PC', 's4.14'),
  ('Back', 0, 'Presses Back', 'The tab "Only on device", as it was left', 's4.28')]),
 ('s4.14', 'Use helper: the three steps', 'setup', '4.14', [
  ('?', 'Is the helper opened on the PC?', [('yes', '"Transfer games" leads to the two ways', 'hw38'), ('not yet', 'The page stays as it is. Nothing has to be typed or pressed here', None)]),
  ('?', 'Does the helper see this handheld?', [('yes, over Wi-Fi', 'The page says what to press there next, and "Helper connected"', 's4.24'), ('it works with another handheld', 'The page says "Helper in use"', 's4.27'), ('no', 'The three steps stay. A handheld on a cable, or a server on another device, needs nothing here', None)]),
  ('?', 'Has the server new games?', [('yes, and no more come', 'The page says how many are new, with a tick, and has Continue', 's4.25'), ('yes, and the number still grows', 'The three steps stay until one more look finds the same number', None), ('not yet', 'The app asks the server to look through its library every two minutes', None)]),
  ('Back', 0, 'Presses Back', 'The page "Use helper" was pressed on. The game library reads and compares again', 's4.5')]),
 ('s4.24', 'Use helper: the helper sees this handheld', 'setup', '4.24', [
  ('?', 'A button pressed for this handheld?', [('yes', 'The page counts the games as they arrive', 's4.15'), ('not yet', 'The page stays as it is', None)]),
  ('?', 'Is the helper still there?', [('yes', 'The page stays as it is', None), ('no', 'The three steps are back', 's4.14')]),
  ('Back', 0, 'Presses Back', 'The page "Use helper" was pressed on. The game library reads and compares again', 's4.5')]),
 ('s4.27', 'Use helper: the helper works with another handheld', 'setup', '4.27', [
  ('?', 'Is the helper free?', [('yes', 'The page says "Helper connected"', 's4.24'), ('not yet', 'The page stays as it is', None)]),
  ('Back', 0, 'Presses Back', 'The page "Use helper" was pressed on. The game library reads and compares again', 's4.5')]),
 ('s4.15', 'Use helper: games are being copied', 'setup', '4.15', [
  ('?', 'Every game arrived?', [('yes', 'The page says "Complete" with how many', 's4.16'), ('all but some', 'The page says how many failed, with "Details on PC"', 's4.26'), ('Stop pressed, or the helper closed', 'The page says "Stopped" with how many arrived', 's4.17'), ('Wi-Fi lost, or the handheld asleep', 'The page says "Stopped". The games that arrived whole are kept', 's4.17')]),
  ('Back', 0, 'Presses Back', 'The page "Use helper" was pressed on. The games go on moving, also when the player goes on with setup', 's4.5')]),
 ('s4.16', 'Use helper: every game has arrived', 'setup', '4.16', [
  ('?', 'Upload or Download pressed again on the PC?', [('yes', 'The page counts the games of the new run', 's4.15'), ('no', 'The page keeps the result', None)]),
  ('Continue', 0, 'Presses Continue', 'The game library, which reads and compares again, with the new games in it', 's4.5'),
  ('Back', 0, 'Presses Back', 'The three steps, for more games', 's4.14')]),
 ('s4.26', 'Use helper: some games were not copied', 'setup', '4.26', [
  ('?', 'Upload or Download pressed again on the PC?', [('yes', 'The page counts the games of the new run', 's4.15'), ('no', 'The page keeps the result', None)]),
  ('Continue', 0, 'Presses Continue', 'The game library, which reads and compares again, with the new games in it', 's4.5'),
  ('Back', 0, 'Presses Back', 'The three steps, for more games', 's4.14')]),
 ('s4.17', 'Use helper: the copying stopped early', 'setup', '4.17', [
  ('?', 'Upload or Download pressed again on the PC?', [('yes', 'It goes on with what is left', 's4.15'), ('no', 'The page keeps the result', None)]),
  ('Continue', 0, 'Presses Continue', 'The game library, which reads and compares again, with the new games in it', 's4.5'),
  ('Back', 0, 'Presses Back', 'The three steps, for more games', 's4.14')]),
 ('s4.25', 'Use helper: the server has more games', 'setup', '4.25', [
  ('?', 'Has the server still more games?', [('yes', 'The number grows', None), ('no', 'The page stays as it is', None)]),
  ('Continue', 0, 'Presses Continue', 'The game library, which reads and compares again, with the new games in it', 's4.5'),
  ('Back', 0, 'Presses Back', 'The three steps, for more games', 's4.14')]),
 ('s4.18', 'Set up game library: everything in place', 'setup', '4.18', [
  ('Next', 0, 'Presses Next', 'Appearance', 's5'),
  ('Back', 0, 'Presses Back', 'Games folder, with the pick ticked', 's4.30')]),
 ('s4.19', 'Set up game library, opened from Settings', 'setup', '4.19', [
  ('Nintendo DS', 0, 'Presses A on a console', 'Its tile is ticked, and Download stands where Use helper was', 's4.6'),
  ('Only on device', 0, 'Presses RB, wherever the highlight is, or taps the tab', 'The other tab opens', 's4.28'),
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens. Which way games go is chosen on the PC', 's4.14'),
  ('Back', 0, 'Presses Back', 'Settings, at "Games"', None)]),
 ('s5', 'Appearance', 'setup', '5', [
  ('Next', 0, 'Presses Next', 'Your saves. What was picked is kept. With nothing picked the look stays as it is', 's6.1'),
  ('Back', 0, 'Presses Back', 'Set up game library, as it was left', 's4.5')]),
 ('s6.1', 'Your saves', 'setup', '6.1', [
  ('?', 'Any emulator found?', [('yes', 'They stand as cards, and the main button is Sync', None), ('no', 'The strip says "No emulators found" and the main button is Done', 's6.7')]),
  ('Sync', 0, 'Presses Sync', 'The app looks through each emulator and shows it as it goes', 's6.2'),
  ('Back', 0, 'Presses Back', 'Appearance', 's5')]),
 ('s6.2', 'Your saves: syncing', 'setup', '6.2', [
  ('?', 'Any emulator locked?', [('no', 'Every emulator has its mark. The button is Done', 's6.4'), ('yes', 'They carry the lock. Unlock is offered once, for all of them', 's6.3'), ('a save needs a decision', 'Its emulator\'s card carries the red mark. The button is Done', 's6.8'), ('a save was passed over', 'The strip counts it, with the gray mark. The button is Done', 's6.9'), ('games are missing on the server', 'The strip says how many, with "Use helper"', 's6.10'), ('some saves synced, and games missing', 'The strip says both, with "Use helper"', 's6.11'), ('server not reached', 'The strip says "Server not reached" and the main button is "Sync", as when the page opened', 's6.5')]),
  ('?', 'An emulator with no save yet?', [('yes', 'Its card carries the gray mark', 's6.6'), ('no', 'Its card has its tick', None)])]),
 ('s6.3', 'Your saves: some are locked', 'setup', '6.3', [
  ('Unlock', 0, 'Presses Unlock', 'The Unlock page', 'sU'),
  ('?', 'Are games missing on the server as well?', [('yes', 'Unlock comes first. The games are said once nothing is locked', None), ('no', 'Nothing is said of games', None)]),
  ('Done', 0, 'Presses Done', 'Home. The locked emulators stay locked, and Home says so', None)]),
 ('s6.4', 'Your saves: done', 'setup', '6.4', [
  ('Done', 0, 'Presses Done', 'Home', None)]),
 ('s6.5', 'Your saves: server not reached', 'setup', '6.5', [
  ('Sync', 0, 'Presses Sync', 'The app tries again', 's6.2'),
  ('Back', 0, 'Presses Back', 'Appearance', 's5'),
  ('?', 'Does the server answer again?', [('yes, and a look got through', 'The step has its result by itself', 's6.4'), ('not yet', 'The page stays as it is', None)]),
  ('?', 'Did a sync go through here before?', [('yes, and the step was opened again', 'The strip says "Server not reached", and the main button is "Done". Setup ends and Home opens', None), ('no', 'The main button is "Sync"', None)])]),
 ('s6.6', 'Your saves: an emulator with no save yet', 'setup', '6.6', [
  ('Done', 0, 'Presses Done', 'Home. The emulator with the gray mark waits for its first save', None)]),
 ('s6.7', 'Your saves: no emulator found', 'setup', '6.7', [
  ('Done', 0, 'Presses Done', 'Home, which says "No emulators found"', None),
  ('Back', 0, 'Presses Back', 'Appearance', 's5')]),
 ('s6.8', 'Your saves: a save needs a decision', 'setup', '6.8', [
  ('Done', 0, 'Presses Done', 'Home. Its bottom card shows the game and "Two different saves", with the two saves to press', None),
  ('Back', 0, 'Presses Back', 'Appearance', 's5')]),
 ('s6.9', 'Your saves: some saves not synced', 'setup', '6.9', [
  ('Done', 0, 'Presses Done', 'Home. The app tries those saves again by itself', None),
  ('Back', 0, 'Presses Back', 'Appearance', 's5')]),
 ('s6.10', 'Your saves: games missing on the server', 'setup', '6.10', [
  ('Use helper', 0, 'Presses Use helper', 'The helper\'s page opens, with its three steps. Back leads here again', 's4.14'),
  ('?', 'Back from the helper: more games there?', [('yes', 'The main button is "Sync" again', 's6.1'), ('no', 'The page stands as it was', None)]),
  ('?', 'Does a save need a decision as well?', [('yes', 'Disko says "One save needs you. I\'ll show you on Home."', None), ('no', 'Disko says "Your server needs these games."', None)]),
  ('Done', 0, 'Presses Done', 'Home. The saves of those games sync once the server has the games', None),
  ('Back', 0, 'Presses Back', 'Appearance', 's5')]),
 ('s6.11', 'Your saves: some synced, games missing on the server', 'setup', '6.11', [
  ('Use helper', 0, 'Presses Use helper', 'The helper\'s page opens, with its three steps. Back leads here again', 's4.14'),
  ('?', 'Back from the helper: more games there?', [('yes', 'The main button is "Sync" again', 's6.1'), ('no', 'The page stands as it was', None)]),
  ('?', 'Does a save need a decision as well?', [('yes', 'Disko says "One save needs you. I\'ll show you on Home."', None), ('no', 'Disko says "Your server needs these games."', None)]),
  ('Done', 0, 'Presses Done', 'Home. The saves of those games sync once the server has the games', None),
  ('Back', 0, 'Presses Back', 'Appearance', 's5')]),
 ('sU', 'The Unlock page', 'setup', 'Ua', [
  ('Open', 0, 'Presses Open, on Enter the pairing code', 'Android\'s own page opens and PixelRelay waits for the code. Wireless debugging is tapped there, then "Pair device with pairing code", and the code is typed into the PixelRelay notification', None),
  ('?', 'Every step done?', [('yes', 'Every row has its tick and the main button Done stands beside Back', 'sUb'), ('not yet', 'Each row ticks by itself as Android reports it', None), ('no Wi-Fi', 'Row 3 says "Turn Wi-Fi on" and has no button until it is on', 'sUc')]),
  ('Back', 0, 'Presses Back', 'Your saves, as it was', 's6.3')]),
 ('sUb', 'The Unlock page: every row ticked', 'setup', 'Ub', [
  ('Done', 0, 'Presses Done', 'Back to where it was opened from. Your saves shows the unlocked emulators being looked at, then their marks', 's6.2'),
  (None, 0, 'Presses B', 'Done is pressed with it', 's6.2')]),
 ('sUc', 'The Unlock page: no Wi-Fi', 'setup', 'Uc', [
  ('?', 'Wi-Fi on?', [('yes', 'Row 3 says "Needs Wi-Fi" and has Open again', 'sU'), ('not yet', 'Row 3 says "Turn Wi-Fi on" and has no button', None)]),
  ('Back', 0, 'Presses Back', 'Your saves, as it was', 's6.3')]),
 ('sUd', 'The Unlock page: what Unlock is used for', 'setup', 'Ud', [
  ('Open', 0, 'Presses Open, on Enter the pairing code', 'Android\'s own page for Wireless debugging opens. Nothing in the strip under the rows can be pressed', None),
  ('Back', 0, 'Presses Back', 'Your saves, as it was', 's6.3')]),
 ('s3.14', 'The server page, opened from Settings', 'setup', '3.14', [
  ('Use another', 0, 'Presses Use another', 'The warning of Sign out comes up, with Cancel highlighted', None),
  ('Back', 0, 'Presses Back', 'Settings, at "Server". Nothing is changed', None),
  ('?', 'What is pressed in the warning?', [('Cancel, or B', 'The warning closes. The server stays connected', None), ('Sign out', 'The app forgets the server. Saves, games and earlier saves stay. The page shows the two ways to a server', 's3.15')])]),
 ('s3.15', 'The server page from Settings: not connected', 'setup', '3.15', [
  ('Type', 0, 'Presses Type', 'The field for the address, with the keyboard', 's3.8'),
  ('Set up', 0, 'Presses Set up', 'The two steps that are done on the PC', 's3.5'),
  ('Back', 0, 'Presses Back', 'The part of Settings the page was opened from, which says "Not connected"', None),
  ('?', 'Server found on the network?', [('yes', 'A row for it comes up with Connect, as in setup', None), ('no', 'The strip says so. The two ways stay', None)]),
  ('?', 'Code approved?', [('yes', 'The page shows the "Connected" row, with "Use another"', 's3.14'), ('refused, or run out', 'The row says so, with "Try again"', None)])]),
 ('hw1', 'PixelRelay Helper: start', 'helper', '1', [
  ('Set up server', 0, 'Clicks the card Set up server', 'A page comes at once: the helper looks at the PC', 'hw2'),
  ('Connect server', 0, 'Clicks the card Connect server', 'A server that is there is used', None),
  ('?', 'Is a server connected already?', [('yes', 'It is looked for', 'hw36'), ('no, but RomM is on this PC', 'Two cards: this PC, or another', 'hw29'), ('no, and none is on this PC', 'The two fields are empty', 'hw31'), ('not known after a moment', 'The page says that it is looked for', 'hw30')]),
  ('Transfer games', 0, 'Clicks the card Transfer games', 'The two ways games go', 'hw38'),
  ('?', 'Is there a server for the games?', [('yes', 'The two ways', 'hw38'), ('no', 'The page says that one is needed', 'hw39'), ('its RomM is older than 5.5', 'The page says which version is needed', 'hw81'), ('it does not answer', 'The page says what is not reached', 'hw37')]),
  (None, 0, 'Presses Tab, then Space', 'Tab goes from one thing to the next, with a thin frame on it. Space presses it', None)]),
 ('hw2', 'PixelRelay Helper: looking at the PC', 'helper', '2', [
  ('Back', 0, 'Clicks Back, or presses Esc', 'The start page. No other page comes up there by itself', 'hw1'),
  ('?', 'What is on this PC?', [('no server', 'The page with the folder', 'hw3'), ('a server that runs', 'Its address, straight away', 'hw82'), ('one whose RomM is older than 5.5', 'The page says which version is needed', 'hw81'), ('one that runs, with no account', 'The page for the account', 'hw13'), ('a server that is stopped', 'The page with Start server', 'hw15'), ('a setup that was begun', 'It goes on at the step it was at', 'hw10')])]),
 ('hw3', 'PixelRelay Helper: where the server goes', 'helper', '3', [
  ('Change', 0, 'Clicks Change', 'Windows\' own window for choosing a folder opens', None),
  ('Next', 0, 'Clicks Next, or presses Enter', 'The first page of the installation steps, each with its reason', 'hw4'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The start page', 'hw1'),
  ('?', 'Can the folder be used?', [('yes', 'A line says what happens to it, with the free room', None), ('no', 'One line says what is wrong, and Next is dim', 'hw20')]),
  ('?', 'Is a server there that does not run?', [('yes', 'The player is asked which one', 'hw21'), ('no', 'It goes on', None)]),
  ('?', 'Can this PC run it?', [('yes', 'It goes on', None), ('no', 'The page for a known problem says the one reason', 'hw27')]),
  ('?', 'Is Docker there, and virtualization on?', [('yes', 'The first page does not come. The second has Install', 'hw6'), ('no', 'The first page', 'hw4')])]),
 ('hw4', 'PixelRelay Helper: installation steps, first page', 'helper', '4', [
  ('Accept Docker terms', 0, 'Clicks the tick box', 'Install lights up', None),
  ('View', 0, 'Clicks View', 'Docker\'s terms open in the browser', None),
  ('Options', 0, 'Clicks Options', 'The two options', 'hw7'),
  ('Install', 0, 'Clicks Install, once it is lit', 'Windows asks for permission', 'hw8'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The page with the folder', 'hw3'),
  ('?', 'Is virtualization on already?', [('yes', 'Its row has a tick', 'hw5'), ('no', 'It is the first thing to do', None)]),
  ('?', 'Is Docker on this PC already?', [('yes', 'Its row has a tick, and there are no terms to accept', None), ('no', 'The tick box in its row is empty, and Install is dim', None)]),
  ('?', 'Is Docker there, but closed?', [('yes', 'Install opens it first, and looks again before anything is written', None), ('it finds a server', 'The player is asked which one', 'hw21'), ('it finds data of an earlier one', 'The player is asked what to do with it', 'hw22')])]),
 ('hw5', 'PixelRelay Helper: virtualization is on already', 'helper', '5', [
  ('Accept Docker terms', 0, 'Clicks the tick box', 'Install lights up', None),
  ('Install', 0, 'Clicks Install, once it is lit', 'Docker is installed', 'hw10'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The page with the folder', 'hw3')]),
 ('hw6', 'PixelRelay Helper: installation steps, second page', 'helper', '6', [
  ('Install', 0, 'Clicks Install, or presses Enter', 'RomM is set up', 'hw11'),
  ('Options', 0, 'Clicks Options', 'The two options', 'hw7'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The page with the folder', 'hw3')]),
 ('hw7', 'PixelRelay Helper: options', 'helper', '7', [
  ('Start with Windows', 0, 'Clicks the row', 'Its switch changes. The line says what off means', None),
  ('Handheld access', 0, 'Clicks the row', 'Its switch changes. The line says what off means', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The page it was opened from. The switches stay as they are', 'hw4')]),
 ('hw8', 'PixelRelay Helper: permission required', 'helper', '8', [
  ('Cancel', 0, 'Clicks Cancel', 'The question whether to stop here', 'hw19'),
  ('?', 'What does the player tell Windows?', [('yes', 'The steps of the first page begin', 'hw9'), ('yes, but only after Cancel and Stop', 'Nothing is changed', None), ('no', 'The page "Permission denied". Nothing was changed', 'hw27')])]),
 ('hw9', 'PixelRelay Helper: turning on virtualization', 'helper', '9', [
  ('Cancel', 0, 'Clicks Cancel, or closes the window', 'The question whether to stop here', 'hw19'),
  ('?', 'Is virtualization on in the PC itself?', [('yes', 'It goes on', None), ('no', 'The page says how to turn it on', 'hw23')]),
  ('?', 'Does Windows need a restart?', [('yes', 'The page for the restart', 'hw12'), ('no', 'Docker is installed', 'hw10')]),
  ('?', 'Did something go wrong?', [('a known problem', 'Its own heading, line and button', 'hw27'), ('anything else', 'The step is named, with the log', 'hw28'), ('no', 'It goes on', None)])]),
 ('hw10', 'PixelRelay Helper: installing Docker', 'helper', '10', [
  ('Cancel', 0, 'Clicks Cancel, or closes the window', 'The question whether to stop here', 'hw19'),
  ('?', 'Does Docker wait for an answer?', [('yes', 'The page says what it may ask', 'hw24'), ('no', 'It goes on', None)]),
  ('?', 'Did something go wrong?', [('a known problem', 'Its own heading, line and button', 'hw27'), ('anything else', 'The step is named, with the log', 'hw28'), ('no', 'It goes on', None)]),
  ('?', 'Does Docker run?', [('yes', 'The second page comes and goes on by itself', 'hw11'), ('not yet', 'The ring at Docker turns', None)])]),
 ('hw11', 'PixelRelay Helper: installing, second page', 'helper', '11', [
  ('Cancel', 0, 'Clicks Cancel, or closes the window', 'The question whether to stop here', 'hw19'),
  ('?', 'Did something go wrong?', [('a known problem', 'Its own heading, line and button', 'hw27'), ('anything else', 'The step is named, with the log', 'hw28'), ('no', 'It goes on', None)]),
  ('?', 'Does RomM have an account?', [('not yet', 'RomM opens in the browser', 'hw13'), ('yes', 'The page with the address', 'hw14')])]),
 ('hw12', 'PixelRelay Helper: the restart', 'helper', '12', [
  ('Restart now', 0, 'Clicks Restart now', 'The PC restarts. The helper does not open by itself', None),
  ('Later', 0, 'Clicks Later', 'The window closes. Nothing is lost', None),
  ('?', 'Opened again, was the PC restarted?', [('yes', 'Set up server goes on with Docker', 'hw10'), ('no, or only shut down', 'Set up server leads to this page again', None)])]),
 ('hw13', 'PixelRelay Helper: the account', 'helper', '13', [
  ('Open again', 0, 'Clicks Open again', 'RomM opens in the browser once more', None),
  ('Close', 0, 'Clicks Close', 'The window closes. Set up server leads back to this page', None),
  ('?', 'Is the account made?', [('yes', 'It goes on by itself', 'hw14'), ('not yet', 'The page waits', None)])]),
 ('hw14', 'PixelRelay Helper: a new server is ready', 'helper', '14', [
  ('Copy', 0, 'Clicks Copy', 'The address is copied, and the button says Copied', None),
  ('Transfer games', 0, 'Clicks Transfer games', 'Two ways, with this server, for a player who copies games first', 'hw38'),
  ('Options', 0, 'Clicks Options', 'The two options, and the folder the server is in', 'hw83'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The start page', 'hw1'),
  ('?', 'Is PixelRelay opened on the handheld?', [('yes', 'It finds the server by itself', 's3.2a'), ('it waits at "I need a server"', 'It says "Server found", and Continue connects', 's3.6'), ('not yet', 'The page stays as it is', None)]),
  ('?', 'Can handhelds reach it?', [('yes', 'The page stays as it is', None), ('no', 'The page says what blocks them, with Allow', 'hw25'), ('they are not to', 'The address is for this PC only', 'hw26')])]),
 ('hw15', 'PixelRelay Helper: a server that is stopped', 'helper', '15', [
  ('Start server', 0, 'Clicks Start server, or presses Enter', 'Docker is opened and the server is started', 'hw16'),
  ('Open folder', 0, 'Clicks Open folder', 'The folder opens in Windows', None),
  ('Options', 0, 'Clicks Options', 'The two options, or one for a server somebody else set up', 'hw7'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The start page', 'hw1')]),
 ('hw16', 'PixelRelay Helper: starting, Docker', 'helper', '16', [
  ('Cancel', 0, 'Clicks Cancel, or closes the window', 'The question whether to stop here', 'hw19'),
  ('?', 'Does Docker answer?', [('yes', 'Its row has the tick, and RomM is started', 'hw17'), ('it waits for the player', 'The page says what it may ask', 'hw24'), ('no', 'The page for a known problem', 'hw27')])]),
 ('hw17', 'PixelRelay Helper: starting, RomM', 'helper', '17', [
  ('Cancel', 0, 'Clicks Cancel, or closes the window', 'The question whether to stop here', 'hw19'),
  ('?', 'Does RomM answer?', [('yes', 'Its row has the tick, and the address is looked up', 'hw18'), ('no', 'The page for a known problem', 'hw27')])]),
 ('hw18', 'PixelRelay Helper: starting, the address', 'helper', '18', [
  ('Cancel', 0, 'Clicks Cancel, or closes the window', 'The question whether to stop here', 'hw19'),
  ('?', 'Is there an account?', [('yes', 'The third tick, and then the page with the address', 'hw82'), ('no', 'RomM opens in the browser', 'hw13'), ('its RomM is older than 5.5', 'The page says which version is needed', 'hw81')])]),
 ('hw19', 'PixelRelay Helper: stop the installation', 'helper', '19', [
  ('Stop', 0, 'Clicks Stop', 'The installation steps, where those that are done have their ticks', 'hw4'),
  ('Continue', 0, 'Clicks Continue, or presses Enter', 'The installation goes on', 'hw10')]),
 ('hw20', 'PixelRelay Helper: a folder that does not fit', 'helper', '20', [
  ('Change', 0, 'Clicks Change', 'Windows\' own window for choosing a folder opens. With one that fits, Next is lit', 'hw3'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The start page', 'hw1')]),
 ('hw21', 'PixelRelay Helper: a server is there already', 'helper', '21', [
  ('Select', 0, 'Clicks Select at Use existing server', 'Nothing in it is changed. The page with Start', 'hw15'),
  ('Select', 1, 'Clicks Select at Install new server', 'The setup goes on with a folder of its own. Both stay', 'hw4'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The page with the folder', 'hw3')]),
 ('hw22', 'PixelRelay Helper: data of an earlier server', 'helper', '22', [
  ('Select', 0, 'Clicks Select at Install new server', 'The setup goes on with a folder of its own. The previous data is kept', 'hw4'),
  ('Change', 0, 'Clicks Change at Use existing server', 'Windows\' own window for choosing a folder opens. With the folder of that server, it is used as it is', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The page with the folder', 'hw3')]),
 ('hw23', 'PixelRelay Helper: virtualization is off', 'helper', '23', [
  ('Restart', 0, 'Clicks Restart', 'Windows asks for permission, and the PC restarts into its BIOS', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The installation steps', 'hw4'),
  ('?', 'Is it on afterward?', [('yes', 'Set up server goes on', 'hw10'), ('no', 'The same page, and its heading is "Virtualization still disabled"', None)])]),
 ('hw24', 'PixelRelay Helper: Docker action required', 'helper', '24', [
  ('Show Docker', 0, 'Clicks Show Docker', 'Docker\'s window comes to the front', None),
  ('Cancel', 0, 'Clicks Cancel', 'The question whether to stop here', 'hw19'),
  ('?', 'Does Docker run now?', [('yes', 'It goes on by itself with RomM', 'hw11'), ('its window was closed', 'The page "Docker not running"', 'hw27')])]),
 ('hw25', 'PixelRelay Helper: handhelds cannot reach it yet', 'helper', '25', [
  ('Allow', 0, 'Clicks Allow, or presses Enter', '"Permission required" comes at once, and Windows asks', 'hw85'),
  ('Options', 0, 'Clicks Options', 'The two options', 'hw7'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The start page', 'hw1')]),
 ('hw26', 'PixelRelay Helper: ready, for this PC only', 'helper', '26', [
  ('Copy', 0, 'Clicks Copy', 'The address is copied, and the button says Copied', None),
  ('Transfer games', 0, 'Clicks Transfer games, or presses Enter', 'Two ways, with this server', 'hw38'),
  ('Options', 0, 'Clicks Options', 'The two options, and the folder the server is in', 'hw83'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The start page', 'hw1')]),
 ('hw27', 'PixelRelay Helper: a known problem', 'helper', '27', [
  ('Try again', 0, 'Clicks Try again, or presses Enter', 'It goes on at the step where it stopped', 'hw10'),
  ('Details', 0, 'Clicks Details', 'The last lines of the log', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The installation steps', 'hw4')]),
 ('hw28', 'PixelRelay Helper: something went wrong', 'helper', '28', [
  ('Try again', 0, 'Clicks Try again, or presses Enter', 'It begins at the step that is named', 'hw10'),
  ('Copy', 0, 'Clicks Copy', 'The lines are copied, without the name of the Windows user', None),
  ('Open log', 0, 'Clicks Open log', 'The whole log opens', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The installation steps', 'hw4')]),
 ('hw29', 'PixelRelay Helper: connect server, RomM is on this PC', 'helper', '29', [
  ('This PC', 0, 'Clicks the card This PC', 'Its address, with nothing typed', 'hw82'),
  ('NAS or another PC', 0, 'Clicks the card NAS or another PC', 'The address and the games folder', 'hw31'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The start page, or the connected server', 'hw1'),
  ('?', 'Does the server on this PC run?', [('yes', '"Server ready"', 'hw82'), ('no', '"Server stopped", with one press to start it', 'hw15'), ('its RomM is older than 5.5', 'The page says which version is needed', 'hw81')])]),
 ('hw30', 'PixelRelay Helper: connect server, looking on this PC', 'helper', '30', [
  ('Back', 0, 'Clicks Back, or presses Esc', 'The start page. The looking ends', 'hw1'),
  ('?', 'Is RomM on this PC?', [('yes', 'Two cards: this PC, or another', 'hw29'), ('no', 'The two fields', 'hw31'), ('not known yet', 'The ring goes on turning', None)])]),
 ('hw31', 'PixelRelay Helper: connect server', 'helper', '31', [
  ('Check', 0, 'Clicks Check, or leaves the field', 'The helper asks at that address', None),
  ('Browse', 0, 'Clicks Browse', 'Windows\' own window for choosing a folder', None),
  ('RomM guide', 0, 'Clicks RomM guide', 'RomM\'s own guide opens in the browser', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The two cards when RomM is on this PC, else the start page', 'hw1'),
  ('?', 'Is it a RomM server that can be used?', [('yes', 'A green tick, with its version', None), ('nothing answers', 'One line under the field', 'hw33'), ('no account, too old, or a certificate', 'One line names the one reason, as in "RomM 5.5 or newer required". Connect stays dim', None)]),
  ('?', 'Is the folder this server\'s library?', [('yes', 'A green tick, with the free room', 'hw32'), ('no', 'One line under the field says what it is', 'hw34'), ('it cannot be written in', 'The line says "No write access"', None)])]),
 ('hw32', 'PixelRelay Helper: connect server, both are right', 'helper', '32', [
  ('Connect', 0, 'Clicks Connect, or presses Enter', 'The server is connected and remembered', 'hw35'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The two cards when RomM is on this PC, else the start page', 'hw1')]),
 ('hw33', 'PixelRelay Helper: connect server, not reached', 'helper', '33', [
  ('Check', 0, 'Changes the address and clicks Check', 'The helper asks again', 'hw31'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The two cards when RomM is on this PC, else the start page', 'hw1')]),
 ('hw34', 'PixelRelay Helper: connect server, another folder', 'helper', '34', [
  ('Browse', 0, 'Clicks Browse', 'Another folder can be chosen', 'hw31'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The two cards when RomM is on this PC, else the start page', 'hw1')]),
 ('hw35', 'PixelRelay Helper: the connected server is ready', 'helper', '35', [
  ('Copy', 0, 'Clicks Copy', 'The address is copied, and the button says Copied', None),
  ('Open folder', 0, 'Clicks Open folder', 'The games folder opens in Windows', None),
  ('Transfer games', 0, 'Clicks Transfer games, or presses Enter', 'Two ways, with this server', 'hw38'),
  ('Other server', 0, 'Clicks Other server', 'The two cards when RomM is on this PC, else the two fields with the address of today', 'hw31'),
  ('?', 'Is RomM on this PC as well?', [('yes', '"Other server" leads to the two cards', 'hw29'), ('no', 'It leads to the two fields', 'hw31')]),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The start page', 'hw1')]),
 ('hw36', 'PixelRelay Helper: looking for the connected server', 'helper', '36', [
  ('?', 'Do the address and the folder answer?', [('both', 'Its page, with the address and the folder', 'hw35'), ('one of them, or neither', 'The page says what is not reached', 'hw37')]),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The start page', 'hw1')]),
 ('hw37', 'PixelRelay Helper: server not reached', 'helper', '37', [
  ('Try again', 0, 'Clicks Try again, or presses Enter', 'The helper asks again', None),
  ('?', 'Do the address and the folder answer?', [('both', 'It goes on where it was to go', 'hw35'), ('one of them', 'That one has a green tick and "Reached"', None), ('neither', 'The page stays as it is', None)]),
  ('Other server', 0, 'Clicks Other server', 'The two cards when RomM is on this PC, else the two fields with the address of today', 'hw31'),
  ('?', 'Is RomM on this PC as well?', [('yes', '"Other server" leads to the two cards', 'hw29'), ('no', 'It leads to the two fields', 'hw31')]),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The start page', 'hw1')]),
 ('hw38', 'PixelRelay Helper: transfer games', 'helper', '38', [
  ('Add to server', 0, 'Clicks the card Add to server', 'Where the games are', 'hw40'),
  ('Sync with handheld', 0, 'Clicks the card Sync with handheld', 'Which handheld', 'hw56'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The start page', 'hw1')]),
 ('hw39', 'PixelRelay Helper: transfer games, no server yet', 'helper', '39', [
  ('Set up server', 0, 'Clicks the card Set up server', 'The helper looks at the PC', 'hw2'),
  ('Connect server', 0, 'Clicks the card Connect server', 'The address and the games folder, since no RomM is on this PC', 'hw31'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The start page', 'hw1')]),
 ('hw40', 'PixelRelay Helper: add to server, the source', 'helper', '40', [
  ('This PC', 0, 'Clicks the card This PC', 'Windows\' own window. What is chosen is looked through', 'hw44'),
  ('NAS or network', 0, 'Clicks the card NAS or network', 'Windows\' own window, at the network', 'hw44'),
  ('USB drive', 0, 'Clicks the card USB drive', 'The page of the USB drive alone', 'hw42'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The two tasks', 'hw38'),
  ('?', 'Is a folder chosen in Windows\' window?', [('yes', 'It is looked through', 'hw44'), ('no, the window was closed', 'The three cards are there as before', None)]),
  ('?', 'Can the folder be used?', [('yes', 'It is looked through', 'hw44'), ('no', 'One line says why', None)]),
  ('?', 'Is a USB drive there already?', [('yes', 'Its card says how many', 'hw41'), ('no', 'It says "Plug a USB drive into this PC"', None)])]),
 ('hw41', 'PixelRelay Helper: add to server, a USB drive is there', 'helper', '41', [
  ('This PC', 0, 'Clicks the card This PC', 'Windows\' own window. What is chosen is looked through', 'hw44'),
  ('NAS or network', 0, 'Clicks the card NAS or network', 'Windows\' own window, at the network', 'hw44'),
  ('USB drive', 0, 'Clicks the card USB drive', 'Its list', 'hw43'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The two tasks', 'hw38')]),
 ('hw42', 'PixelRelay Helper: USB drive, none there yet', 'helper', '42', [
  ('Back', 0, 'Clicks Back, or presses Esc', 'The three cards', 'hw40'),
  ('?', 'Is a drive plugged in?', [('yes', 'Its row comes by itself', 'hw43'), ('not yet', 'The page stays as it is', None)])]),
 ('hw43', 'PixelRelay Helper: USB drive, which drive', 'helper', '43', [
  ('Browse', 0, 'Clicks Browse at the drive', 'Windows\' own window, at that drive', 'hw44'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The three cards', 'hw40'),
  ('?', 'Can the folder be used?', [('yes', 'It is looked through', 'hw44'), ('no', 'One line says why', None)]),
  ('?', 'Was the last drive taken out?', [('yes', 'The page says again what to do', 'hw42'), ('no', 'The list stays', None)])]),
 ('hw44', 'PixelRelay Helper: searching', 'helper', '44', [
  ('Back', 0, 'Clicks Back, or presses Esc', 'The choice of the source. The searching ends', 'hw40'),
  ('?', 'What was found?', [('games', 'They stand there by console', 'hw45'), ('some, and others are there already', 'The new ones, with how many are there already', 'hw46'), ('every game is there already', 'The page says "No games to copy"', 'hw52'), ('no games', 'The line says "No games in folder"', None)])]),
 ('hw45', 'PixelRelay Helper: what was found', 'helper', '45', [
  ('Show', 0, 'Clicks Show at the folders', 'The folders to check', 'hw53'),
  ('Show', 1, 'Clicks Show at the files', 'The files that are not included', 'hw54'),
  ('Add folder', 0, 'Clicks Add folder', 'Another folder is looked through as well, and the numbers grow', 'hw44'),
  ('Copy', 0, 'Clicks Copy, or presses Enter', 'The games are copied. The files in the player\'s folder stay', 'hw48'),
  ('Move', 0, 'Clicks Move', 'It asks first', 'hw47'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The choice of the source. Nothing was copied', 'hw40'),
  ('?', 'Room for the games?', [('yes', 'Copy is lit', None), ('no', 'The server\'s part says how little is free', 'hw51')]),
  ('?', 'May they be moved?', [('both folders on drives of this PC', 'Move stands beside Copy', None), ('network, OneDrive, or a server elsewhere', 'Copy stands alone', None)])]),
 ('hw46', 'PixelRelay Helper: what was found, the second time', 'helper', '46', [
  ('Copy', 0, 'Clicks Copy, or presses Enter', 'Only the new games are copied', 'hw48'),
  ('Move', 0, 'Clicks Move', 'It asks first', 'hw47'),
  ('Add folder', 0, 'Clicks Add folder', 'Another folder is looked through as well, and the numbers grow', 'hw44'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The choice of the source. Nothing was copied', 'hw40')]),
 ('hw47', 'PixelRelay Helper: move asks first', 'helper', '47', [
  ('Move', 1, 'Clicks Move. Enter does not press it', 'The games are copied and compared, and each is then deleted in its old folder', 'hw48'),
  ('Cancel', 0, 'Clicks Cancel, or presses Esc', 'What was found. Nothing was copied or deleted', 'hw45'),
  ('?', 'Is the copy the same as the game?', [('yes', 'The game leaves its old folder', None), ('no, or it cannot be compared', 'The game stays, with its reason', None)])]),
 ('hw48', 'PixelRelay Helper: games go to the server', 'helper', '48', [
  ('Stop', 0, 'Clicks Stop', 'Disko stands still. What arrived whole stays', 'hw55'),
  ('?', 'Is every game there?', [('yes, copied', 'Disko has arrived', 'hw49'), ('yes, moved', 'Disko has arrived', 'hw50'), ('all but some', 'The count has both numbers, and each game has its reason behind Show', 'hw49'), ('not yet', 'He goes on along the line, and each console gets its color with its first game', None)]),
  ('?', 'Is a folder or a drive gone?', [('yes', 'It stops, and "Not found" stands on that side', 'hw55'), ('no', 'It goes on', None)])]),
 ('hw49', 'PixelRelay Helper: copied', 'helper', '49', [
  ('Close', 0, 'Clicks Close, or presses Enter', 'The window closes. The player goes on at the handheld: "Set up game library" shows the new games', 's4.5'),
  ('Add more', 0, 'Clicks Add more', 'The choice of the source', 'hw40'),
  ('Show', 0, 'Clicks Show at the folders', 'The folders to check', 'hw53'),
  ('Show', 1, 'Clicks Show at the files', 'The files that are not included', 'hw54')]),
 ('hw50', 'PixelRelay Helper: moved', 'helper', '50', [
  ('Close', 0, 'Clicks Close, or presses Enter', 'The window closes. The player goes on at the handheld: "Set up game library" shows the new games', 's4.5'),
  ('Add more', 0, 'Clicks Add more', 'The choice of the source', 'hw40'),
  ('Show', 0, 'Clicks Show at the folders', 'The folders to check', 'hw53'),
  ('Show', 1, 'Clicks Show at the files', 'The files that are not included', 'hw54')]),
 ('hw51', 'PixelRelay Helper: not enough storage', 'helper', '51', [
  ('Add folder', 0, 'Clicks Add folder', 'Another folder is looked through as well, and the numbers grow', 'hw44'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The choice of the source. Nothing was copied', 'hw40'),
  ('?', 'Are both folders on the same drive?', [('yes', 'Move is lit when the largest game fits', 'hw47'), ('no', 'Copy and Move are dim', None)])]),
 ('hw52', 'PixelRelay Helper: nothing to copy', 'helper', '52', [
  ('Add folder', 0, 'Clicks Add folder', 'Another folder is looked through as well, and the numbers grow', 'hw44'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The choice of the source', 'hw40')]),
 ('hw53', 'PixelRelay Helper: folders to check', 'helper', '53', [
  ('Console', 0, 'Clicks Console and picks one', 'One answer is for the whole folder, and its games are counted', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The page from which Show was pressed', 'hw45')]),
 ('hw54', 'PixelRelay Helper: files not included', 'helper', '54', [
  ('Back', 0, 'Clicks Back, or presses Esc', 'The page from which Show was pressed', 'hw45')]),
 ('hw55', 'PixelRelay Helper: stopped', 'helper', '55', [
  ('Copy', 0, 'Clicks Copy, or presses Enter', 'It goes on with what is left', 'hw48'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The choice of the source. The games that arrived stay', 'hw40')]),
 ('hw56', 'PixelRelay Helper: cable or Wi-Fi', 'helper', '56', [
  ('USB cable', 0, 'Clicks the card USB cable', 'The page of the cable alone', 'hw59'),
  ('Wi-Fi', 0, 'Clicks the card Wi-Fi', 'The search begins. Windows may ask about the network', 'hw62'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The two tasks', 'hw38'),
  ('?', 'Is a handheld on the cable already?', [('yes', 'The first card says how many', 'hw57'), ('no', 'It says "Plug your handheld into this PC"', None)]),
  ('?', 'Is the server on this PC?', [('yes', 'Both ways can be taken', None), ('no', 'The card Wi-Fi is paler', 'hw58')])]),
 ('hw57', 'PixelRelay Helper: cable or Wi-Fi, handhelds on the cable', 'helper', '57', [
  ('USB cable', 0, 'Clicks the card USB cable', 'Their list', 'hw60'),
  ('Wi-Fi', 0, 'Clicks the card Wi-Fi', 'The search begins. Windows may ask about the network', 'hw62'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The two tasks', 'hw38')]),
 ('hw58', 'PixelRelay Helper: cable or Wi-Fi, the server on another device', 'helper', '58', [
  ('USB cable', 0, 'Clicks the card USB cable', 'The page of the cable alone', 'hw59'),
  ('Wi-Fi', 0, 'Clicks the paler card', 'Nothing', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The two tasks', 'hw38')]),
 ('hw59', 'PixelRelay Helper: cable, no handheld yet', 'helper', '59', [
  ('Back', 0, 'Clicks Back, or presses Esc', 'The two ways, cable and Wi-Fi', 'hw56'),
  ('?', 'Is a handheld set to File transfer?', [('yes, connected and unlocked', 'Its row comes by itself', 'hw60'), ('not yet', 'The page stays as it is', None)])]),
 ('hw60', 'PixelRelay Helper: cable, which handheld', 'helper', '60', [
  ('Select', 0, 'Clicks Select at the handheld', 'Its games folder', 'hw66'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The two ways, cable and Wi-Fi', 'hw56'),
  ('?', 'Is one more connected?', [('yes', 'It gets a row by itself. From the fourth on there is a scroll bar', 'hw61'), ('no', 'The list stays as it is', None)]),
  ('?', 'Has it a games folder?', [('yes', 'It stands on top', 'hw66'), ('no', 'A new one is offered for each storage', 'hw67')]),
  ('?', 'Was the last one disconnected?', [('yes', 'The page says again where to press', 'hw59'), ('no', 'The list stays', None)])]),
 ('hw61', 'PixelRelay Helper: cable, more than three', 'helper', '61', [
  ('Select', 0, 'Clicks Select at the handheld', 'Its games folder', 'hw66'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The two ways, cable and Wi-Fi', 'hw56')]),
 ('hw62', 'PixelRelay Helper: Wi-Fi, searching', 'helper', '62', [
  ('Back', 0, 'Clicks Back, or presses Esc', 'The two ways, cable and Wi-Fi', 'hw56'),
  ('?', 'Has the handheld called?', [('yes', 'Its row stands there', 'hw63'), ('not yet', 'The ring goes on turning', None)]),
  ('?', 'May the helper use the network?', [('yes', 'The handheld can call', None), ('Windows was told no', 'The page says where to allow it', 'hw64'), ('another program has the port', 'The page says so', 'hw65')])]),
 ('hw63', 'PixelRelay Helper: Wi-Fi, the handheld is there', 'helper', '63', [
  ('Select', 0, 'Clicks Select at the handheld', 'No folder is asked for. The two are compared', 'hw68'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The two ways, cable and Wi-Fi', 'hw56')]),
 ('hw64', 'PixelRelay Helper: Wi-Fi, blocked by Windows', 'helper', '64', [
  ('Back', 0, 'Clicks Back, or presses Esc', 'The two ways, cable and Wi-Fi', 'hw56'),
  ('?', 'Is the helper allowed in the firewall now?', [('yes', 'The search goes on', 'hw62'), ('no', 'The page stays as it is', None)])]),
 ('hw65', 'PixelRelay Helper: Wi-Fi, the port in use', 'helper', '65', [
  ('Try again', 0, 'Clicks Try again', 'The helper asks for the port once more', 'hw62'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The two ways, cable and Wi-Fi', 'hw56')]),
 ('hw66', 'PixelRelay Helper: its games folder', 'helper', '66', [
  ('Select', 0, 'Clicks Select', 'The handheld and the server are compared', 'hw68'),
  ('Browse', 0, 'Clicks Browse', 'Windows\' own window, at the handheld', 'hw68'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'Which handheld', 'hw60')]),
 ('hw67', 'PixelRelay Helper: a handheld with no games', 'helper', '67', [
  ('Select', 0, 'Clicks Select at SD card', 'The two are compared. The folder is made with the first game', 'hw68'),
  ('Select', 1, 'Clicks Select at Internal storage', 'The two are compared. The folder is made on the internal storage, with the first game', 'hw68'),
  ('Browse', 0, 'Clicks Browse', 'Windows\' own window, at the handheld', 'hw68'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'Which handheld', 'hw60')]),
 ('hw68', 'PixelRelay Helper: comparing', 'helper', '68', [
  ('Back', 0, 'Clicks Back, or presses Esc', 'Which handheld. The comparing ends', 'hw60'),
  ('?', 'Done?', [('yes', 'Three rows say what is missing where', 'hw69'), ('not yet', 'The count goes on', None)])]),
 ('hw69', 'PixelRelay Helper: what is missing where', 'helper', '69', [
  ('Upload', 0, 'Clicks Upload, or presses Enter', 'The games the server lacks go to it', 'hw72'),
  ('Download', 0, 'Clicks Download', 'Which consoles', 'hw75'),
  ('Show', 0, 'Clicks Show', 'The files that are not included', 'hw54'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'Which handheld', 'hw60'),
  ('?', 'Games of several files, over Wi-Fi?', [('yes', 'The row says how many more there are, with "Use cable"', 'hw84'), ('no', 'The row has one number', None)]),
  ('?', 'Does every game fit on the server?', [('yes', 'Upload is lit', None), ('no', 'The row says "Not enough storage", and Upload is dim', 'hw70')]),
  ('?', 'Is the handheld still there?', [('yes', 'The buttons are lit', None), ('no, over Wi-Fi', 'The foot says where to press on it', 'hw71'), ('no, by cable', 'Under its name stands "Not connected", and the buttons are dim', None)])]),
 ('hw70', 'PixelRelay Helper: the games do not fit on the server', 'helper', '70', [
  ('Download', 0, 'Clicks Download', 'Which consoles', 'hw75'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The two ways, cable and Wi-Fi', 'hw56'),
  ('?', 'Is there room on the server now?', [('yes', 'Upload is lit', 'hw69'), ('no', 'The page stays as it is', None)])]),
 ('hw71', 'PixelRelay Helper: the handheld on Wi-Fi has gone', 'helper', '71', [
  ('Show', 0, 'Clicks Show', 'The files that are not included', 'hw54'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The two ways, cable and Wi-Fi', 'hw56'),
  ('?', 'Is "Use helper" open on it again?', [('yes', 'The buttons are lit again', 'hw69'), ('not yet', 'The page stays as it is', None)])]),
 ('hw72', 'PixelRelay Helper: upload', 'helper', '72', [
  ('Stop', 0, 'Clicks Stop', 'Disko stands still. What arrived whole stays', None),
  ('?', 'Is every game there?', [('yes, by cable', 'The three rows, with new numbers. The player goes on at the handheld', 'hw73'), ('yes, over Wi-Fi', 'The three rows, with new numbers. Nothing is left to do', 'hw74'), ('all but some, over Wi-Fi', 'The three rows, with "305 of 308 copied" at the bar', 'hw86'), ('all but some, by cable', 'The three rows, with both numbers at the bar. Show has each reason', 'hw73'), ('not yet', 'Disko goes on along the line', None)]),
  ('?', 'Was the cable pulled out?', [('yes', 'It stops. What arrived whole stays', 'hw80'), ('no', 'It goes on', None)])]),
 ('hw73', 'PixelRelay Helper: uploaded', 'helper', '73', [
  ('Close', 0, 'Clicks Close, or presses Enter', 'The window closes. The player goes on at the handheld: "Set up game library" shows the new games', 's4.5'),
  ('Download', 0, 'Clicks Download', 'Which consoles', 'hw75'),
  ('Show', 0, 'Clicks Show', 'The files that are not included', 'hw54'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'Which handheld', 'hw60')]),
 ('hw74', 'PixelRelay Helper: uploaded, over Wi-Fi', 'helper', '74', [
  ('Close', 0, 'Clicks Close, or presses Enter', 'The window closes', None),
  ('Download', 0, 'Clicks Download', 'Which consoles', 'hw75'),
  ('Show', 0, 'Clicks Show', 'The files that are not included', 'hw54'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'Which handheld', 'hw60')]),
 ('hw75', 'PixelRelay Helper: download, which consoles', 'helper', '75', [
  ('Game Boy Advance', 0, 'Clicks a console', 'Its tick goes or comes, and the count with it', None),
  ('Select all', 0, 'Clicks Select all', 'Every console is ticked', None),
  ('Download', 0, 'Clicks Download, or presses Enter', 'The games of the ticked consoles go to the handheld, each into its console\'s folder', 'hw77'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The three rows. Nothing was copied', 'hw69'),
  ('?', 'Is a console ticked, and does it fit?', [('yes', 'Download is lit', None), ('none is ticked', 'Download is dim', None), ('it does not fit', 'The handheld\'s part says how little is free, and Download is dim until a tick is taken off', 'hw76')])]),
 ('hw76', 'PixelRelay Helper: download, more is ticked than fits', 'helper', '76', [
  ('Game Boy Advance', 0, 'Clicks a console', 'Its tick goes, and the count with it', None),
  ('?', 'Does the rest fit?', [('yes', 'Download is lit', 'hw75'), ('no', 'Download stays dim', None)]),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The three rows. Nothing was copied', 'hw69')]),
 ('hw77', 'PixelRelay Helper: download', 'helper', '77', [
  ('Stop', 0, 'Clicks Stop', 'Disko stands still. What arrived whole stays', None),
  ('?', 'Is every game there?', [('yes, by cable', 'The three rows. The player goes on at the handheld', 'hw78'), ('yes, over Wi-Fi', 'The three rows', 'hw79'), ('all but some, over Wi-Fi', 'The three rows, with "305 of 308 copied" at the bar', 'hw86'), ('all but some, by cable', 'The three rows, with both numbers at the bar. Show has each reason', 'hw78'), ('not yet', 'Disko goes on, from the right to the left', None)]),
  ('?', 'Was the cable pulled out?', [('yes', 'It stops. What arrived whole stays', 'hw80'), ('no', 'It goes on', None)])]),
 ('hw78', 'PixelRelay Helper: downloaded, by cable', 'helper', '78', [
  ('Close', 0, 'Clicks Close, or presses Enter', 'The window closes. The player goes on at the handheld: "Set up game library" shows the new games', 's4.5'),
  ('Download', 0, 'Clicks Download', 'Which consoles', 'hw75'),
  ('Show', 0, 'Clicks Show', 'The files that are not included', 'hw54'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'Which handheld', 'hw60')]),
 ('hw79', 'PixelRelay Helper: downloaded, over Wi-Fi', 'helper', '79', [
  ('Download', 0, 'Clicks Download', 'Which consoles', 'hw75'),
  ('Close', 0, 'Clicks Close, or presses Enter', 'The window closes', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'Which handheld', 'hw60')]),
 ('hw80', 'PixelRelay Helper: cable pulled out', 'helper', '80', [
  ('Not connected', 0, 'Connects the cable again', 'The button is lit, and goes on with what is left', 'hw72'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'Which handheld. The games that arrived stay', 'hw60')]),
 ('hw81', 'PixelRelay Helper: a RomM the app cannot use', 'helper', '81', [
  ('Try again', 0, 'Clicks Try again, or presses Enter', 'The server is looked at once more', None),
  ('?', 'Is its RomM 5.5 or newer now?', [('yes, from Set up server or Connect server', '"Server ready"', 'hw82'), ('yes, from Transfer games', 'The two ways games go', 'hw38'), ('not yet', 'The page stays as it is', None)]),
  ('RomM guide', 0, 'Clicks RomM guide', 'RomM\'s own guide opens in the browser', None),
  ('Open folder', 0, 'Clicks Open folder', 'The server\'s folder opens in Windows, for the update', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The start page', 'hw1')]),
 ('hw82', 'PixelRelay Helper: a server that was ready before', 'helper', '82', [
  ('Transfer games', 0, 'Clicks Transfer games, or presses Enter', 'Two ways, with this server', 'hw38'),
  ('Copy', 0, 'Clicks Copy', 'The address is copied, and the button says Copied', None),
  ('Options', 0, 'Clicks Options', 'The two options, and the folder the server is in', 'hw83'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The start page', 'hw1'),
  ('?', 'Can handhelds reach it?', [('yes', 'The page stays as it is', None), ('no', 'The page says what blocks them, with Allow', 'hw25'), ('they are not to', 'The address is for this PC only', 'hw26')])]),
 ('hw83', 'PixelRelay Helper: options of a server that is ready', 'helper', '83', [
  ('Start with Windows', 0, 'Clicks Start with Windows', 'Its switch changes. The line says what off means', None),
  ('Handheld access', 0, 'Clicks Handheld access', 'Its switch changes. The line says what off means', None),
  ('Open folder', 0, 'Clicks Open folder', 'The folder opens in Windows', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The page it was opened from. The switches stay as they are', 'hw82')]),
 ('hw84', 'PixelRelay Helper: what is missing where, over Wi-Fi', 'helper', '84', [
  ('Upload', 0, 'Clicks Upload, or presses Enter', 'The games that can go over Wi-Fi go to the server', 'hw72'),
  ('Download', 0, 'Clicks Download', 'Which consoles', 'hw75'),
  ('Show', 0, 'Clicks Show at Several files', 'The games that need the cable, by name', 'hw87'),
  ('?', 'Can any game go over Wi-Fi?', [('yes', 'The row has both numbers, and Upload', None), ('no', 'The row says "3 games · Use cable" and has no button', None)]),
  ('?', 'Is the handheld still there?', [('yes', 'The buttons are lit', None), ('no', 'The foot says where to press on it', 'hw71')]),
  ('Back', 0, 'Clicks Back, or presses Esc', 'Which handheld', 'hw63')]),
 ('hw85', 'PixelRelay Helper: Allow, permission required', 'helper', '85', [
  ('Cancel', 0, 'Clicks Cancel', 'The page before. A late Yes to Windows changes nothing', 'hw25'),
  ('?', 'What does the player tell Windows?', [('yes, for a new server', 'Its address is there, and the handheld comes next', 'hw14'), ('yes, for one that was there', 'Its address is there', 'hw82'), ('no, or it did not go through', 'The page before is back, with "Change failed"', 'hw25'), ('not yet', 'The ring goes on turning', None)])]),
 ('hw86', 'PixelRelay Helper: some games were not copied', 'helper', '86', [
  ('Close', 0, 'Clicks Close, or presses Enter', 'The window closes', None),
  ('Show', 0, 'Clicks Show', 'The games that were not copied, each with its reason', 'hw88'),
  ('Upload', 0, 'Clicks Upload', 'The games the server still lacks go to it', 'hw72'),
  ('Download', 0, 'Clicks Download', 'Which consoles', 'hw75'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'Which handheld', 'hw63')]),
 ('hw87', 'PixelRelay Helper: games of several files', 'helper', '87', [
  ('Back', 0, 'Clicks Back, or presses Esc', 'The three rows', 'hw84')]),
 ('hw88', 'PixelRelay Helper: games that were not copied', 'helper', '88', [
  ('Back', 0, 'Clicks Back, or presses Esc', 'The three rows', 'hw86')])])

# Who the player is on each sheet: what is in the hand, and what this way has told them by now.
# 'the handheld' and 'the PC' name the device the player looks at; 'the PC, with the handheld beside it' where both are needed.
H, P, B = 'the handheld', 'the PC', 'the PC, with the handheld beside it'
HANDS = {
 's1': (H, 'nothing yet. Three pictures say what the app does'),
 's2.1': (H, 'that saves follow the player. Each row says what its permission is for'),
 's2.2': (H, 'that saves follow the player. Each row says what its permission is for'),
 's3.1': (H, 'that saves and games are kept on a server, and what it is called: RomM'),
 's3.2a': (H, 'that this server is on the own network'),
 's3.2b': (H, 'which server it is. That the player signs in to RomM and approves, here or on a phone, stands on the page'),
 's3.18': (H, 'the code, and that the server does not answer just now'),
 's3.19': (H, 'that a server is needed, and that Wi-Fi has to be turned on'),
 's3.20': (H, 'the two steps for the PC, and that Wi-Fi has to be turned on'),
 's3.2c': (H, 'that the handheld is connected to the server'),
 's3.5': (H + ', then the PC', 'that a server is needed. Where PixelRelay Helper is got and what to choose in it stand here'),
 's3.16': (H + ', back from the PC', 'that the server runs, and that its account is still to be made on the PC'),
 's3.6': (H + ', back from the PC', 'that the new server is there and has an account'),
 's3.8': (H, 'the address of the own server'),
 's3.17': (H, 'the address that was typed, which is still there'),
 's3.9': (H, 'that nothing answers at the address that was typed'),
 's3.11': (H, 'that there is more than one server on the network, by address and version'),
 's3.12': (H, 'that a new server is there, and that its account is made on the PC'),
 's3.13': (H, 'that the code was refused, or came too late'),
 's3.14': (H, 'everything setup said, and which server is connected'),
 's3.15': (H, 'that this handheld is signed out, and that saves need a server'),
 's4.32': (H, 'that the server is connected, and that the handheld is searched for games'),
 's4.31': (H, 'which folder was found, by its full path'),
 's4.29': (H, 'which folders were found, by their full paths'),
 's4.30': (H, 'which folder was picked. Every download goes there'),
 's4.33': (H, 'that no folder with games was found'),
 's4.1': (H, 'which folder the games are in. They are read by themselves'),
 's4.2': (H, 'how many games were found, and which folder has no console yet'),
 's4.3': (H, 'how many games are on the handheld'),
 's4.4': (H, 'how many games are on the handheld, and that the server does not answer'),
 's4.5': (H, 'which consoles the server has, and the room on the handheld. PixelRelay Helper is named by Disko'),
 's4.28': (H, 'which games only this handheld has, and that their saves are not synced'),
 's4.6': (H, 'what is ticked, and how many games and how much that is by console'),
 's4.7': (H, 'that what is ticked does not fit'),
 's4.8': (H, 'that the games come by themselves, also when setup goes on'),
 's4.9': (H, 'that this console is complete, and that the others still come'),
 's4.10': (H, 'which consoles the server has, and that the handheld has no folder for games'),
 's4.11': (H, 'that the server has no games yet'),
 's4.12': (H, 'which games of this console the server lacks, by name'),
 's4.14': (H + ', on the way to the PC', 'that games are missing. What the helper is, where to get it and what to choose in it stand here for the first time'),
 's4.24': (B, 'that the helper has found this handheld, and the name it has there'),
 's4.27': (B, 'that the helper is busy with another handheld'),
 's4.15': (B, 'that Upload or Download was pressed on the PC, and how many games are there'),
 's4.16': (H + ', back from the PC', 'that every game has arrived'),
 's4.26': (H + ', back from the PC', 'how many games have arrived, and how many have not'),
 's4.17': (H + ', back from the PC', 'that it stopped, and how many games arrived'),
 's4.25': (H + ', back from the PC', 'that the games copied on the PC are on the server, and how many are new'),
 's4.18': (H, 'that every game is in both places'),
 's4.19': (H, 'everything setup said. The page is opened for more games'),
 's5': (H, 'that the games are settled. Both choices can be changed later'),
 's6.1': (H, 'which emulators the app found'),
 's6.2': (H, 'which emulator is looked at, and how far it is'),
 's6.3': (H, 'how many saves are synced, and which emulators Android locks'),
 's6.4': (H, 'that every save is synced, and that this goes on by itself'),
 's6.5': (H, 'that the server does not answer. Which saves are synced stands on the cards'),
 's6.6': (H, 'which emulator has no save yet'),
 's6.7': (H, 'that the app found no emulator here'),
 's6.8': (H, 'that one save needs a choice, and that Home asks for it'),
 's6.9': (H, 'how many saves were passed over. The app tries them again by itself'),
 's6.10': (H, 'how many games the server lacks, and that their saves do not sync until it has them'),
 's6.11': (H, 'how many saves are synced, and how many games the server still lacks'),
 'sU': (H, 'that Android locks the saves of some emulators, and that this is done once'),
 'sUb': (H, 'that all four steps are done'),
 'sUc': (H, 'that Wi-Fi is needed for the third step'),
 'sUd': (H, 'what the app uses Unlock for'),
 'hw1': (P, 'that the program is about a server and about games. The name RomM is on the second card'),
 'hw2': (P, 'that the PC is looked at first, and that nothing is changed'),
 'hw3': (P, 'that a server for games and saves is set up here'),
 'hw4': (P, 'the folder. What Docker and virtualization are for stands in their rows'),
 'hw5': (P, 'the folder, and that virtualization is there already'),
 'hw6': (P, 'the folder, and that Docker is there already'),
 'hw7': (P, 'that both are on, and what off would mean'),
 'hw8': (P, 'the steps that come, and that Windows asks for permission'),
 'hw9': (P, 'the steps, and which one is running'),
 'hw10': (P, 'the steps, and which one is running'),
 'hw11': (P, 'that Docker is there, and that the account comes last'),
 'hw12': (P, 'why the PC restarts, and that Set up server goes on afterward'),
 'hw13': (P, 'that the server runs, and that the account is made in the browser'),
 'hw14': (P, 'that the server runs and has an account. The page says that the handheld comes next'),
 'hw15': (P, 'that a server is there and does not run'),
 'hw16': (P, 'that the server is being started, and the three things that takes'),
 'hw17': (P, 'that Docker runs, and that RomM is next'),
 'hw18': (P, 'that Docker and RomM run'),
 'hw19': (P, 'what is done already, and what stays of it'),
 'hw20': (P, 'what is wrong with the folder'),
 'hw21': (P, 'that a server is there already, and in which folder'),
 'hw22': (P, 'that data of an earlier server is there, and that nothing of it is deleted'),
 'hw23': (P, 'that something has to be turned on in the PC itself, and where'),
 'hw24': (P, 'that Docker waits for an answer in its own window'),
 'hw25': (P, 'that the server is ready, and what keeps handhelds from it'),
 'hw26': (P, 'that the server is ready for this PC alone, as was chosen'),
 'hw27': (P, 'which step stopped, and the one reason'),
 'hw28': (P, 'which step failed, and that the games were not touched'),
 'hw29': (P, 'that RomM was found here'),
 'hw30': (P, 'that a server that is there is to be used'),
 'hw31': (P, 'that RomM runs somewhere else, and its address in the browser'),
 'hw32': (P, 'that the address and the folder are right'),
 'hw33': (P, 'that nothing answers at the address'),
 'hw34': (P, 'that the server answers, and that the folder is not its library'),
 'hw35': (P, 'which server is connected. It was opened for the games'),
 'hw36': (P, 'which server is looked for'),
 'hw37': (P, 'which of the two is not reached, the address or the folder'),
 'hw38': (P, 'that a server is there, and the two ways games can go'),
 'hw39': (P, 'that games need a server first'),
 'hw40': (P, 'that the games go to the server. Where they are is asked now'),
 'hw41': (P, 'that the games go to the server, and that a USB drive was found'),
 'hw42': (P, 'that the games are on a USB drive, which is still to be plugged in'),
 'hw43': (P, 'which USB drives are there'),
 'hw44': (P, 'which folder is looked through'),
 'hw45': (P, 'how many games were found, by console, and what stays out'),
 'hw46': (P, 'how many games are new, and how many the server has already'),
 'hw47': (P, 'how many games would be moved, and what is deleted after that'),
 'hw48': (P, 'how many games go to the server, and how far it is'),
 'hw49': (P, 'that the games are on the server. The page says that the handheld comes next'),
 'hw50': (P, 'that the games are on the server alone. The page says that the handheld comes next'),
 'hw51': (P, 'how much the games need, and how little is free'),
 'hw52': (P, 'that the server has every game of this folder'),
 'hw53': (P, 'which folders have no console yet, with a few of their files'),
 'hw54': (P, 'which files stay out, each with its reason'),
 'hw55': (P, 'how many games arrived before it stopped'),
 'hw56': (B, 'that games go between a handheld and the server'),
 'hw57': (B, 'how many handhelds are on the cable'),
 'hw58': (B, 'that only the cable can be used with this server'),
 'hw59': (B, 'that the cable was chosen. How the handheld is set for it stands here'),
 'hw60': (B, 'which handhelds are there, by name'),
 'hw61': (B, 'which handhelds are there, by name'),
 'hw62': (B, 'that Wi-Fi was chosen, and which page is opened on the handheld'),
 'hw63': (B, 'that the handheld is found, by name'),
 'hw64': (B, 'that Windows keeps the handheld out, and where it is allowed'),
 'hw65': (B, 'that another program is in the way'),
 'hw66': (B, 'which handheld it is, and the games folder that was found on it'),
 'hw67': (B, 'which handheld it is, and that it has no games folder'),
 'hw68': (B, 'which handheld it is. The two are compared'),
 'hw69': (B, 'what is missing on which side'),
 'hw70': (B, 'what is missing on which side, and that the server has too little room'),
 'hw71': (B, 'what is missing on which side, and that the handheld has gone'),
 'hw72': (B, 'which way the games go, and how far it is'),
 'hw73': (B, 'that the games are on the server. The page says that the handheld comes next'),
 'hw74': (B, 'that the games are on the server, and that PixelRelay is open on the handheld'),
 'hw75': (B, 'which consoles the handheld lacks, and the room on it'),
 'hw76': (B, 'that what is ticked does not fit on the handheld'),
 'hw77': (B, 'which way the games go, and how far it is'),
 'hw78': (B, 'that the games are on the handheld. The page says that the handheld comes next'),
 'hw79': (B, 'that the games are on the handheld, where PixelRelay is open'),
 'hw80': (B, 'that the cable is out, and that what arrived stays'),
 'hw82': (P, 'that the server runs. It was opened for the games'),
 'hw83': (P, 'that the server is ready, and what off would mean'),
 'hw84': (B, 'what is missing on which side, and which games need the cable'),
 'hw85': (P, 'why handhelds are blocked, and that Windows asks for permission'),
 'hw86': (B, 'how many games came, and how many are still missing'),
 'hw87': (B, 'which games need the cable'),
 'hw88': (B, 'which games did not come, each with its reason'),
 'hw81': (P, 'that a server is there, which version it has and which is needed'),
}
