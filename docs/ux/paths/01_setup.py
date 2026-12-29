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
  ('?', 'Server found on the network?', [('yes', 'It is shown on top, with Connect', 's3.2a'), ('several', 'Each has a row of its own with its own Connect, the newest first', 's3.11'), ('one with no account yet', 'Its row says "Make your account on the PC" and has no button', 's3.12'), ('not yet', 'The page stays as it is, still searching. The highlight is on "I HAVE A SERVER"', None), ('search ended, none found', 'The strip says "No server found" and the two cards stay', 's3.10')]),
  ('Type', 0, 'Presses Type', 'One field for the address stands in place of the two cards, the on-screen keyboard opens, and the main button is Connect', 's3.8'),
  ('Set up', 0, 'Presses Set up', 'The app fetches the server setup', 's3.3'),
  ('Back', 0, 'Presses Back', 'Access', 's2.1')]),
 ('s3.2a', 'Server: found', 'setup', '3.2a', [
  ('Connect', 0, 'Presses Connect', 'The app asks the server for a code and shows it', 's3.2b')]),
 ('s3.2b', 'Server: approve this code', 'setup', '3.2b', [
  ('Open', 0, 'Presses Open', 'The server\'s own page opens in the browser. The player approves the code there', None),
  ('?', 'Code approved?', [('yes', 'The row says Connected and Next lights up', 's3.2c'), ('refused, or run out', 'The row says "Code refused" or "Code expired" and its button is "Try again"', 's3.13')])]),
 ('s3.2c', 'Server: connected', 'setup', '3.2c', [
  ('Next', 0, 'Presses Next', 'Set up game library opens', 's4.1')]),
 ('s3.3', 'I need a server: the server setup is fetched', 'setup', '3.3', [
  ('?', 'Server setup fetched?', [('yes', 'The card says where it is, and the four steps appear', 's3.5'), ('no internet', 'The card says so, with Retry', 's3.4')]),
  ('Back', 0, 'Presses Back', 'The first server page', 's3.1')]),
 ('s3.4', 'I need a server: no internet', 'setup', '3.4', [
  ('Retry', 0, 'Presses Retry', 'The app tries to fetch the server setup again', 's3.3'),
  ('Back', 0, 'Presses Back', 'The first server page', 's3.1')]),
 ('s3.5', 'I need a server: the four steps', 'setup', '3.5', [
  ('?', 'New server on the network?', [('yes', 'The waiting line says "Server found" and Continue lights up', 's3.6'), ('not yet', 'The page stays as it is. Continue stays dim', None)]),
  ('Back', 0, 'Presses Back', 'The first server page', 's3.1')]),
 ('s3.6', 'I need a server: server found', 'setup', '3.6', [
  ('Continue', 0, 'Presses Continue', 'The first server page, with the new server found', 's3.7'),
  ('?', 'Has the new server an account?', [('yes', 'Its row has Connect, with the highlight on it', 's3.7'), ('not yet', 'Its row says "Make your account on the PC" and has no button', 's3.12')])]),
 ('s3.7', 'Server: the new server is found', 'setup', '3.7', [
  ('Connect', 0, 'Presses Connect', 'The code is shown', 's3.2b')]),
 ('s3.8', 'Server: typing the address', 'setup', '3.8', [
  ('Connect', 0, 'Presses Connect', 'The app asks at that address', None),
  ('?', 'Server at that address?', [('yes', 'The app asks it for a code and shows it', 's3.2b'), ('nothing answers', '"Server not found" stands under the field', 's3.9')]),
  ('Back', 0, 'Presses Back', 'The keyboard closes and the two cards are back', 's3.1')]),
 ('s3.9', 'Server: nothing answers at the address', 'setup', '3.9', [
  ('Connect', 0, 'Presses Connect, with the address changed', 'The app asks at that address', None),
  ('?', 'Server at that address?', [('yes', 'The app asks it for a code and shows it', 's3.2b'), ('nothing answers', 'The page stays as it is', None)]),
  ('Back', 0, 'Presses Back', 'The keyboard closes and the two cards are back', 's3.1')]),
 ('s3.10', 'Server: no server found', 'setup', '3.10', [
  ('Type', 0, 'Presses Type', 'The field for the address, with the keyboard', 's3.8'),
  ('Set up', 0, 'Presses Set up', 'The app fetches the server setup', 's3.3'),
  ('Back', 0, 'Presses Back', 'Access', 's2.1')]),
 ('s3.11', 'Server: several servers found', 'setup', '3.11', [
  ('Connect', 0, 'Presses Connect, on the first row', 'The app asks that server for a code and shows it', 's3.2b'),
  ('Connect', 1, 'Presses Connect, on the second row', 'The app asks that server for a code and shows it', 's3.2b'),
  ('Type', 0, 'Presses Type', 'The field for the address, with the keyboard', 's3.8'),
  ('Set up', 0, 'Presses Set up', 'The app fetches the server setup', 's3.3'),
  ('Back', 0, 'Presses Back', 'Access', 's2.1')]),
 ('s3.12', 'Server: a new server with no account yet', 'setup', '3.12', [
  ('?', 'Account made on the PC?', [('yes', 'The row has Connect and the highlight moves to it', 's3.7'), ('not yet', 'The row says "Make your account on the PC" and has no button', None)]),
  ('Type', 0, 'Presses Type', 'The field for the address, with the keyboard', 's3.8'),
  ('Set up', 0, 'Presses Set up', 'The server setup\'s page', 's3.3'),
  ('Back', 0, 'Presses Back', 'Access', 's2.1')]),
 ('s3.13', 'Server: the code is refused', 'setup', '3.13', [
  ('Try again', 0, 'Presses Try again', 'The app asks the server for a new code and shows it, with Open as before', 's3.2b'),
  ('Back', 0, 'Presses Back', 'The first page of the step', 's3.1')]),
 ('s4.1', 'Set up game library: reading', 'setup', '4.1', [
  ('?', 'Games folder found?', [('yes', 'The page compares the games with the server', 's4.3'), ('no', 'The page looks at the server alone, then offers Create', 's4.10'), ('a console not known', 'That folder asks, with Choose', 's4.2')])]),
 ('s4.2', 'Set up game library: a console is not known', 'setup', '4.2', [
  ('Choose', 0, 'Presses Choose', 'A list of consoles opens, and one press answers it', None),
  ('Change', 0, 'Presses Change', 'The folder browser opens. With another folder chosen, the page reads it', 's4.1'),
  ('Next', 0, 'Presses Next', 'The page goes on. Those games are left out until the console is chosen', 's4.3')]),
 ('s4.3', 'Set up game library: comparing', 'setup', '4.3', [
  ('?', 'Comparing done?', [('yes', 'The consoles on the server stand as tiles, and under them the consoles missing on the server', 's4.5'), ('yes, and the server has no games', 'The place of the tiles says "No games on your server yet", and the highlight is on Use helper', 's4.11'), ('yes, and every game is in both places', 'Every tile has its green tick, "Missing on server" says "None", Use helper is dim, and the highlight is on Next', 's4.18'), ('server not reached', 'The strip says "Server not reached" and carries Retry. Next goes on without the comparison', 's4.4')])]),
 ('s4.4', 'Set up game library: server not reached', 'setup', '4.4', [
  ('Retry', 0, 'Presses Retry', 'The page compares again', 's4.3'),
  ('Next', 0, 'Presses Next', 'Appearance. Nothing is compared and nothing is downloaded', 's5'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.5', 'Set up game library: the consoles', 'setup', '4.5', [
  ('Game Boy Advance', 0, 'Presses A on a console under On your server', 'Its tile is ticked. The bar grows by it, and the main button is Download', 's4.6'),
  ('Sega Saturn', 0, 'Presses A on a console that says "No emulator"', 'Nothing happens. It cannot be ticked', None),
  ('Change', 0, 'Presses Change', 'The folder browser opens. With another folder chosen, the page reads it', 's4.1'),
  ('Game Boy Advance', 1, 'Presses A on a console under Missing on server', 'That console\'s games that the server lacks, by name. Nothing is ticked there', 's4.12'),
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens. It says what goes each way: the ticked consoles to the handheld, and every game under Missing on server to the server', 's4.14'),
  ('?', 'Highlight on Use helper?', [('yes', 'Disko says "My helper copies your games." Nothing else on the page changes', 's4.13'), ('no', 'Disko says "Pick what you want here."', None)]),
  ('Next', 0, 'Presses Next', 'Appearance. Nothing is downloaded and nothing is moved', 's5'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.6', 'Set up game library: consoles ticked', 'setup', '4.6', [
  ('Nintendo DS', 0, 'Presses A on a ticked console', 'Its tick is taken away. With nothing ticked the main button is Next again', None),
  ('PlayStation', 0, 'Presses A on another console', 'It is ticked too, and the bar grows by it', None),
  ('?', 'Room for what is ticked?', [('yes', 'Download is lit', None), ('no', 'The bar runs over in red, the room says "Not enough room", and Download and Use helper are dim', 's4.7')]),
  ('Download', 0, 'Presses Download', 'The games of the ticked consoles are fetched in the app, over the network. Each tile fills as its games arrive', 's4.8'),
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens. It says what goes each way: the ticked consoles to the handheld, and every game under Missing on server to the server', 's4.14'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.7', 'Set up game library: not enough room', 'setup', '4.7', [
  ('PlayStation 2', 0, 'Presses A on a ticked console', 'Its tick is taken away. When the rest fits, the room is stated again and Download is lit', 's4.6'),
  ('Change', 0, 'Presses Change', 'The folder browser opens. With another folder chosen, the page reads it', 's4.1'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.8', 'Set up game library: downloading', 'setup', '4.8', [
  ('Game Boy Advance', 0, 'Presses A on a console that is downloading', 'It is unticked and its downloads stop. The other consoles go on', None),
  ('?', 'Every game of a console arrived?', [('yes', 'Its tile turns green, with its tick, and cannot be pressed', 's4.9'), ('not yet', 'The tile says how many have arrived, as in "88 of 212", and fills', None)]),
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens. It says what goes each way: the ticked consoles to the handheld, and every game under Missing on server to the server', 's4.14'),
  ('Next', 0, 'Presses Next', 'Appearance. The downloads go on', 's5'),
  ('Back', 0, 'Presses Back', 'The server step. The downloads go on', 's3.2c')]),
 ('s4.9', 'Set up game library: a console has arrived', 'setup', '4.9', [
  ('Game Boy Advance', 0, 'Presses A on the green tile', 'Nothing happens. It cannot be pressed', None),
  ('Nintendo DS', 0, 'Presses A on the console that is still downloading', 'It is unticked and its downloads stop', None),
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens. It says what goes each way: the ticked consoles to the handheld, and every game under Missing on server to the server', 's4.14'),
  ('Next', 0, 'Presses Next', 'Appearance. The downloads go on', 's5'),
  ('Back', 0, 'Presses Back', 'The server step. The downloads go on', 's3.2c')]),
 ('s4.10', 'Set up game library: no games folder', 'setup', '4.10', [
  ('Create', 0, 'Presses Create', 'A folder named ROMs is made on the SD card, or on internal storage when there is no card. The page says where the games go and the room there, and the tiles can be ticked', 's4.5'),
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens', 's4.14'),
  ('Next', 0, 'Presses Next', 'Appearance. No folder is made and nothing is downloaded', 's5'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.11', 'Set up game library: a server with no games', 'setup', '4.11', [
  ('?', 'Has this handheld games to bring?', [('no', 'The group "Missing on server" is not shown. Use helper is for games on the PC', 's4.24'), ('yes', 'The group stands as always, and Use helper opens the page for both directions', 's4.14')]),
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens, for games on the PC', 's4.24'),
  ('Change', 0, 'Presses Change', 'The folder browser opens. With another folder chosen, the page reads it', 's4.1'),
  ('Next', 0, 'Presses Next', 'Appearance. Nothing is copied', 's5'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.12', 'Set up game library: the games of a console missing on the server', 'setup', '4.12', [
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens. It says what goes each way: the ticked consoles to the handheld, and every game under Missing on server to the server', 's4.14'),
  ('Back', 0, 'Presses Back', 'Back at the page', 's4.5')]),
 ('s4.13', 'Set up game library: the highlight on Use helper', 'setup', '4.13', [
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens. It says what goes each way: the ticked consoles to the handheld, and every game under Missing on server to the server', 's4.14'),
  ('Download', 0, 'Presses Download', 'The games of the ticked consoles are fetched in the app, over the network, and the helper is not needed for them', 's4.8'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.14', 'Set up game library: the helper\'s page', 'setup', '4.14', [
  ('?', 'Which way do games go?', [('both ways', 'Both arrows of the schematic carry the count and size of what goes that way', None), ('nothing is ticked', 'Only the arrow toward the server carries numbers', None), ('nothing is missing on the server', 'Only the arrow toward the handheld carries numbers', None)]),
  ('?', 'Helper open on the server\'s PC?', [('yes', 'The two find each other. The helper\'s window names the handheld and has everything filled in', 'hw3'), ('not yet', 'The strip says "Waiting for the helper". Nothing has to be typed or pressed here', None), ('open on another PC, or Windows was told no', 'The strip goes on saying "Waiting for the helper"', None)]),
  ('?', 'Copy games pressed on the PC?', [('yes', 'Both steps get a tick, and the strip counts the games as they arrive, in both directions together', 's4.15'), ('not yet', 'The strip says "Waiting for the helper"', None)]),
  ('?', 'Server on a Windows PC?', [('yes', 'The helper can be used', None), ('no', 'The helper cannot be used. The player copies the games to the server themselves', None)]),
  ('Back', 0, 'Presses Back', 'Back at the page. Its Next goes on with setup, without the helper', 's4.5')]),
 ('s4.15', 'Set up game library: games moving', 'setup', '4.15', [
  ('?', 'Every game arrived?', [('yes', 'The strip says Done and Continue lights up', 's4.16'), ('Stop pressed, or the helper closed', 'The strip says "Stopped" with how many arrived, and the main button is Continue', 's4.17'), ('Wi-Fi lost, or the handheld asleep', 'The same. The games that arrived whole are kept', 's4.17'), ('one side has no room left', 'The same. The helper\'s window says which side', 's4.17')]),
  ('Back', 0, 'Presses Back', 'Back at the page. The games go on moving, also when the player goes on with setup. Use helper opens this page again', 's4.5')]),
 ('s4.16', 'Set up game library: the helper is done', 'setup', '4.16', [
  ('Continue', 0, 'Presses Continue', 'Back at the page, as the games stand now. A console the helper brought over has its green tile, and one whose games the server now has is no longer under Missing on server', 's4.5')]),
 ('s4.17', 'Set up game library: the helper stopped early', 'setup', '4.17', [
  ('Continue', 0, 'Presses Continue', 'Back at the page, with the new numbers. A console that has not arrived whole is still ticked, and the games the server still lacks stand under Missing on server', 's4.5'),
  ('Back', 0, 'Presses Back', 'Back at the page, with the new numbers', 's4.5')]),
 ('s4.18', 'Set up game library: everything in place', 'setup', '4.18', [
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens, for more games from the PC', 's4.24'),
  ('Change', 0, 'Presses Change', 'The folder browser opens. With another folder chosen, the page reads it', 's4.1'),
  ('Next', 0, 'Presses Next', 'Appearance', 's5'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.19', 'Set up game library, opened from Settings', 'setup', '4.19', [
  ('Nintendo DS', 0, 'Presses A on a console under On your server', 'Its tile is ticked, and Download stands where Next is in setup', 's4.6'),
  ('Change', 0, 'Presses Change', 'The folder browser opens. With another folder chosen, the page reads and compares again', None),
  ('PlayStation', 1, 'Presses A on the console under Missing on server', 'That console\'s games that the server lacks, by name. Nothing is ticked there', 's4.12'),
  ('Use helper', 0, 'Presses Use helper', 'Nothing is copied yet. The helper\'s page opens. It says what goes each way: the ticked consoles to the handheld, and every game under Missing on server to the server', 's4.14'),
  ('Back', 0, 'Presses Back', 'Settings, at "Games"', None)]),
 ('s5', 'Appearance', 'setup', '5', [
  ('Next', 0, 'Presses Next', 'Your saves. What was picked is kept. With nothing picked the look stays as it is', 's6.1'),
  ('Back', 0, 'Presses Back', 'Set up game library, as it was left', 's4.5')]),
 ('s6.1', 'Your saves', 'setup', '6.1', [
  ('?', 'Any emulator found?', [('yes', 'They stand as cards, and the main button is Sync', None), ('no', 'The strip says "No emulators found" and the main button is Done', 's6.7')]),
  ('Sync', 0, 'Presses Sync', 'The app looks through each emulator and shows it as it goes', 's6.2'),
  ('Back', 0, 'Presses Back', 'Appearance', 's5')]),
 ('s6.2', 'Your saves: syncing', 'setup', '6.2', [
  ('?', 'Any emulator locked?', [('no', 'Every emulator has its mark. The button is Done', 's6.4'), ('yes', 'They carry the lock. Unlock is offered once, for all of them', 's6.3'), ('a save needs a decision', 'Its emulator\'s card carries the red mark. The button is Done', 's6.8'), ('server not reached', 'The strip says "Server not reached" and the main button is "Sync", as when the page opened', 's6.5')]),
  ('?', 'An emulator with no save yet?', [('yes', 'Its card carries the gray mark', 's6.6'), ('no', 'Its card has its tick', None)])]),
 ('s6.3', 'Your saves: some are locked', 'setup', '6.3', [
  ('Unlock', 0, 'Presses Unlock', 'The Unlock page', 'sU'),
  ('Done', 0, 'Presses Done', 'Home. The locked emulators stay locked, and Home says so', None)]),
 ('s6.4', 'Your saves: done', 'setup', '6.4', [
  ('Done', 0, 'Presses Done', 'Home', None)]),
 ('s6.5', 'Your saves: server not reached', 'setup', '6.5', [
  ('Sync', 0, 'Presses Sync', 'The app carries on with the emulators not done yet', 's6.2'),
  ('Back', 0, 'Presses Back', 'Appearance', 's5')]),
 ('s6.6', 'Your saves: an emulator with no save yet', 'setup', '6.6', [
  ('Done', 0, 'Presses Done', 'Home. The emulator with the gray mark waits for its first save', None)]),
 ('s6.7', 'Your saves: no emulator found', 'setup', '6.7', [
  ('Done', 0, 'Presses Done', 'Home, which says "No emulators found"', None),
  ('Back', 0, 'Presses Back', 'Appearance', 's5')]),
 ('s6.8', 'Your saves: a save needs a decision', 'setup', '6.8', [
  ('Done', 0, 'Presses Done', 'Home. Its bottom card shows the game and "Two different saves", with the two saves to press', None),
  ('Back', 0, 'Presses Back', 'Appearance', 's5')]),
 ('sU', 'The Unlock page', 'setup', 'Ua', [
  ('Open', 0, 'Presses Open, on Enter the pairing code', 'Android\'s own page opens and PixelRelay waits for the code. Wireless debugging is tapped there, then "Pair device with pairing code", and the code is typed into the PixelRelay notification', None),
  ('?', 'Every step done?', [('yes', 'Every row has its tick and the main button Done stands beside Back', 'sUb'), ('not yet', 'Each row ticks by itself as Android reports it', None), ('no Wi-Fi', 'Row 3 says "Turn Wi-Fi on" and has no button until it is on', 'sUc')]),
  ('Back', 0, 'Presses Back', 'Your saves, as it was', 's6.3')]),
 ('sUb', 'The Unlock page: every row ticked', 'setup', 'Ub', [
  ('Done', 0, 'Presses Done', 'Back to where it was opened from. Your saves shows the unlocked emulators being looked at, then their marks', 's6.2'),
  ('Back', 0, 'Presses Back', 'The same as Done', 's6.2')]),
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
  ('Set up', 0, 'Presses Set up', 'The app fetches the server setup', 's3.3'),
  ('Back', 0, 'Presses Back', 'The part of Settings the page was opened from, which says "Not connected"', None),
  ('?', 'Server found on the network?', [('yes', 'A row for it comes up with Connect, as in setup', None), ('no', 'The strip says so. The two ways stay', None)]),
  ('?', 'Code approved?', [('yes', 'The page shows the "Connected" row, with "Use another"', 's3.14'), ('refused, or run out', 'The row says so, with "Try again"', None)])]),
 ('s4.24', 'The helper\'s page: games on the PC', 'setup', '4.24', [
  ('?', 'Has the server more games now?', [('yes', 'The strip says how many it has, with a tick, and Continue lights up', 's4.25'), ('not yet', 'The strip waits, and the app asks the server to look through its library every two minutes. Nothing has to be pressed here', None)]),
  ('?', 'Is the helper opened on the PC?', [('yes', 'It asks where the games are', 'hw1'), ('not yet', 'The page stays as it is', None)]),
  ('Back', 0, 'Presses Back', 'Back at the page. Its Next goes on with setup, without the helper', 's4.11')]),
 ('s4.25', 'The helper\'s page: the server has the games', 'setup', '4.25', [
  ('Continue', 0, 'Presses Continue', 'Back at the page, which now has its tiles', 's4.5'),
  ('Back', 0, 'Presses Back', 'The same as Continue', 's4.5')]),
 ('hw1', 'PixelRelay Helper: start', 'helper', '1', [
  ('This PC', 0, 'Clicks the card This PC', 'Windows\' own window for choosing a folder opens. The folder is then looked through', 'hw16'),
  ('Handheld', 0, 'Clicks the card Handheld, with none connected', 'The page says how to connect one', 'hw8'),
  ('Server', 0, 'Clicks the card Server, with none connected', 'The same page, with the handheld on the right of the bar', 'hw8'),
  ('Change', 0, 'Clicks Change', 'Windows\' own window for choosing the server\'s folder opens', None),
  (None, 0, 'Presses Tab, then Space', 'Tab goes from one thing to the next, with a thin frame on it. Space presses it', None),
  ('?', 'Is the server\'s folder found?', [('yes', 'It stands at the foot of the page', None), ('no', 'The window opens with a page that asks for it', 'hw15')]),
  ('?', 'Is a handheld connected?', [('yes, with PixelRelay', 'Its page opens by itself, without a click', 'hw3'), ('one by cable, Handheld clicked', 'Handheld leads to its page, where its folder is chosen', 'hw4'), ('one by cable, Server clicked', 'Server leads to the same page, with the handheld on the right', 'hw13'), ('several by cable', 'Handheld and Server lead to a page with a row for each', 'hw12'), ('no', 'The page stays', None)])]),
 ('hw15', 'PixelRelay Helper: server folder not found', 'helper', '15', [
  ('Choose folder', 0, 'Clicks Choose folder, or presses Enter', 'Windows\' own window for choosing a folder opens', None),
  ('?', 'Is the server\'s folder chosen?', [('yes', 'The first page', 'hw1'), ('no', 'The page stays', None)])]),
 ('hw16', 'PixelRelay Helper: looking', 'helper', '16', [
  ('Back', 0, 'Clicks Back, or presses Esc', 'The first page. The looking ends', 'hw1'),
  ('?', 'What is there to copy?', [('games', 'They stand there by console', 'hw2'), ('every game is there already', 'One line says so', 'hw17'), ('no games', 'The line says "No games in it"', None)])]),
 ('hw17', 'PixelRelay Helper: nothing to copy', 'helper', '17', [
  ('Add folder', 0, 'Clicks Add folder', 'Another folder is looked through as well', 'hw16'),
  ('Show', 0, 'Clicks Show', 'The files to check', 'hw7'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The first page', 'hw1')]),
 ('hw2', 'PixelRelay Helper: a folder on the PC, sorted', 'helper', '2', [
  ('Add folder', 0, 'Clicks Add folder', 'Another folder is looked through as well, and the numbers grow', None),
  ('Show', 0, 'Clicks Show', 'The files to check', 'hw7'),
  ('Copy games', 0, 'Clicks Copy games, or presses Enter', 'The games are copied, each into its console\'s folder. The files in the player\'s folder stay', 'hw5'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The first page. Nothing was copied', 'hw1'),
  ('?', 'Room for the games?', [('yes', 'Copy games is lit', None), ('no', 'The side they go to says "Too full" with its free room, the count has the size, and Copy games is dim', 'hw11')]),
  ('?', 'Is a game on the server already?', [('yes', 'It is passed over, and is not among the files to check', None), ('no', 'It is copied', None)])]),
 ('hw11', 'PixelRelay Helper: not enough room', 'helper', '11', [
  ('Add folder', 0, 'Clicks Add folder', 'Another folder is looked through as well. The games still do not fit', None),
  ('Copy games', 0, 'Clicks Copy games', 'Nothing. It is dim', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The first page. Nothing was copied', 'hw1')]),
 ('hw7', 'PixelRelay Helper: the files to check', 'helper', '7', [
  ('Console', 0, 'Clicks the choice of a folder', 'A list of consoles opens. One answer is for the whole folder', None),
  ('Damaged', 0, 'Reads the reason of a file', 'Nothing to press. The file stays where it is', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The page from which Show was pressed', 'hw2')]),
 ('hw8', 'PixelRelay Helper: no handheld connected', 'helper', '8', [
  ('Choose File transfer on it', 0, 'Connects a cable and chooses File transfer on the handheld', 'Windows shows its storage, and the page goes on by itself', 'hw4'),
  ('Open Use helper in PixelRelay', 0, 'Presses Use helper in the app', 'The two find each other over Wi-Fi, and the page of that handheld opens by itself', 'hw3'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The first page', 'hw1'),
  ('?', 'Are several connected by cable?', [('yes', 'They stand there by name, and the player picks one', 'hw12'), ('no', 'The page goes on with the one that is there', None)]),
  ('?', 'Is its USB set to charging only?', [('yes', 'Windows shows none of its storage. The page stays, and its first row says what to choose', None), ('no', 'The page goes on', None)])]),
 ('hw12', 'PixelRelay Helper: several handhelds', 'helper', '12', [
  ('Pocket Duo', 0, 'Clicks the row of a handheld', 'The page of that handheld, where its folder is chosen', 'hw4'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The first page', 'hw1')]),
 ('hw3', 'PixelRelay Helper: a handheld with PixelRelay', 'helper', '3', [
  ('Nova to server', 0, 'Clicks a row', 'Its tick is taken off, and nothing goes that way. Another click ticks it again', None),
  ('Copy games', 0, 'Clicks Copy games, or presses Enter', 'Both ways are copied in one run. The press is also the permission for the handheld the window names', 'hw5'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The first page. Nothing was copied', 'hw1')]),
 ('hw4', 'PixelRelay Helper: without PixelRelay', 'helper', '4', [
  ('Choose folder', 0, 'Clicks Choose folder', 'The folders of the handheld are shown, and the player picks the one with its games', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The first page. Nothing was copied', 'hw1'),
  ('?', 'Is a folder chosen?', [('yes', 'It is looked through, and its games stand there by console', 'hw14'), ('no', 'Copy games is dim. The helper does not guess the folder', None)])]),
 ('hw14', 'PixelRelay Helper: a handheld\'s games', 'helper', '14', [
  ('Change folder', 0, 'Clicks Change folder', 'The folders of the handheld are shown, and the player picks another', None),
  ('Show', 0, 'Clicks Show', 'The files to check', 'hw7'),
  ('Copy games', 0, 'Clicks Copy games, or presses Enter', 'The games are copied to the server, each into its console\'s folder. Those on the handheld stay', 'hw5'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The first page. Nothing was copied', 'hw1')]),
 ('hw13', 'PixelRelay Helper: from the server, folder first', 'helper', '13', [
  ('Choose folder', 0, 'Clicks Choose folder', 'The folders of the handheld are shown, and the player picks the one with its games', None),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The first page. Nothing was copied', 'hw1'),
  ('?', 'Is a folder chosen?', [('yes', 'The server\'s consoles stand there, to be ticked', 'hw9'), ('no', 'Copy games is dim. The helper does not guess the folder', None)])]),
 ('hw9', 'PixelRelay Helper: from the server, consoles', 'helper', '9', [
  ('Game Boy Advance', 0, 'Clicks a console', 'Its tick is set, or taken off. The count and the size change with it', None),
  ('Change folder', 0, 'Clicks Change folder', 'The folders of the handheld are shown, and the player picks another', None),
  ('Copy games', 0, 'Clicks Copy games, or presses Enter', 'The games of the ticked consoles are copied, each into its console\'s folder on the handheld', 'hw5'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The first page. Nothing was copied', 'hw1'),
  ('?', 'Is a console ticked, and does it fit?', [('yes', 'Copy games is lit', None), ('none is ticked', 'Copy games is dim', None), ('it does not fit', 'The handheld\'s part says "Too full" with its free room, and Copy games is dim until a tick is taken off', None)])]),
 ('hw5', 'PixelRelay Helper: copying', 'helper', '5', [
  ('Stop', 0, 'Clicks Stop', 'Disko stands still, and the count says how many were copied. What arrived whole stays', 'hw10'),
  (None, 0, 'Presses Esc', 'Nothing. Only Stop ends the copying', None),
  ('?', 'Was the cable pulled out?', [('yes', 'The copying stops. What arrived whole stays', 'hw19'), ('no', 'It goes on', None)]),
  ('?', 'Is every game copied?', [('yes', 'Disko has arrived at the end of the line', 'hw6'), ('all but some', 'The run went on without them. Each has its reason behind Show', 'hw18'), ('not yet', 'He goes on along the line with the count, and each console gets its color with its first game', None)])]),
 ('hw10', 'PixelRelay Helper: stopped', 'helper', '10', [
  ('Copy games', 0, 'Clicks Copy games, or presses Enter', 'It goes on with what is left', 'hw5'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The first page. The games that were copied stay', 'hw1')]),
 ('hw19', 'PixelRelay Helper: cable pulled out', 'helper', '19', [
  ('Not connected', 0, 'Connects the cable again', 'Copy games is lit, and goes on with what is left', 'hw10'),
  ('Back', 0, 'Clicks Back, or presses Esc', 'The first page. The games that were copied stay', 'hw1')]),
 ('hw18', 'PixelRelay Helper: done, some not copied', 'helper', '18', [
  ('Show', 0, 'Clicks Show', 'The files to check. Each game that was not copied is there with its reason', 'hw7'),
  ('Copy more', 0, 'Clicks Copy more', 'The first page', 'hw1'),
  ('Close', 0, 'Clicks Close, or presses Enter', 'The window closes. Nothing is remembered', None)]),
 ('hw6', 'PixelRelay Helper: done', 'helper', '6', [
  ('Copy more', 0, 'Clicks Copy more', 'The first page', 'hw1'),
  ('Close', 0, 'Clicks Close, or presses Enter', 'The window closes. Nothing is remembered', None)]),
])
