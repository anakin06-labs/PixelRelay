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
  ('Use helper', 0, 'Presses Use helper', 'Nothing moves yet. The helper\'s page opens. It says what goes each way: the ticked consoles to the handheld, and every game under Missing on server to the server', 's4.14'),
  ('?', 'Highlight on Use helper?', [('yes', 'Disko says "My helper moves games over Wi-Fi." Nothing else on the page changes', 's4.13'), ('no', 'Disko says "Pick what you want here."', None)]),
  ('Next', 0, 'Presses Next', 'Appearance. Nothing is downloaded and nothing is moved', 's5'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.6', 'Set up game library: consoles ticked', 'setup', '4.6', [
  ('Nintendo DS', 0, 'Presses A on a ticked console', 'Its tick is taken away. With nothing ticked the main button is Next again', None),
  ('PlayStation', 0, 'Presses A on another console', 'It is ticked too, and the bar grows by it', None),
  ('?', 'Room for what is ticked?', [('yes', 'Download is lit', None), ('no', 'The bar runs over in red, the room says "Not enough room", and Download and Use helper are dim', 's4.7')]),
  ('Download', 0, 'Presses Download', 'The games of the ticked consoles are fetched in the app, over the network. Each tile fills as its games arrive', 's4.8'),
  ('Use helper', 0, 'Presses Use helper', 'Nothing moves yet. The helper\'s page opens. It says what goes each way: the ticked consoles to the handheld, and every game under Missing on server to the server', 's4.14'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.7', 'Set up game library: not enough room', 'setup', '4.7', [
  ('PlayStation 2', 0, 'Presses A on a ticked console', 'Its tick is taken away. When the rest fits, the room is stated again and Download is lit', 's4.6'),
  ('Change', 0, 'Presses Change', 'The folder browser opens. With another folder chosen, the page reads it', 's4.1'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.8', 'Set up game library: downloading', 'setup', '4.8', [
  ('Game Boy Advance', 0, 'Presses A on a console that is downloading', 'It is unticked and its downloads stop. The other consoles go on', None),
  ('?', 'Every game of a console arrived?', [('yes', 'Its tile turns green, with its tick, and cannot be pressed', 's4.9'), ('not yet', 'The tile says how many have arrived, as in "88 of 212", and fills', None)]),
  ('Use helper', 0, 'Presses Use helper', 'Nothing moves yet. The helper\'s page opens. It says what goes each way: the ticked consoles to the handheld, and every game under Missing on server to the server', 's4.14'),
  ('Next', 0, 'Presses Next', 'Appearance. The downloads go on', 's5'),
  ('Back', 0, 'Presses Back', 'The server step. The downloads go on', 's3.2c')]),
 ('s4.9', 'Set up game library: a console has arrived', 'setup', '4.9', [
  ('Game Boy Advance', 0, 'Presses A on the green tile', 'Nothing happens. It cannot be pressed', None),
  ('Nintendo DS', 0, 'Presses A on the console that is still downloading', 'It is unticked and its downloads stop', None),
  ('Use helper', 0, 'Presses Use helper', 'Nothing moves yet. The helper\'s page opens. It says what goes each way: the ticked consoles to the handheld, and every game under Missing on server to the server', 's4.14'),
  ('Next', 0, 'Presses Next', 'Appearance. The downloads go on', 's5'),
  ('Back', 0, 'Presses Back', 'The server step. The downloads go on', 's3.2c')]),
 ('s4.10', 'Set up game library: no games folder', 'setup', '4.10', [
  ('Create', 0, 'Presses Create', 'A folder named ROMs is made on the SD card, or on internal storage when there is no card. The page says where the games go and the room there, and the tiles can be ticked', 's4.5'),
  ('?', 'Anything to move either way?', [('no', 'Use helper is dim', None), ('yes, games are missing on the server', 'Use helper is lit', None)]),
  ('Next', 0, 'Presses Next', 'Appearance. No folder is made and nothing is downloaded', 's5'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.11', 'Set up game library: a server with no games', 'setup', '4.11', [
  ('Use helper', 0, 'Presses Use helper', 'Nothing moves yet. The helper\'s page opens. It says what goes each way: the ticked consoles to the handheld, and every game under Missing on server to the server', 's4.14'),
  ('Game Boy Advance', 0, 'Presses A on a console under Missing on server', 'That console\'s games that the server lacks, by name. Nothing is ticked there', 's4.12'),
  ('Change', 0, 'Presses Change', 'The folder browser opens. With another folder chosen, the page reads it', 's4.1'),
  ('Next', 0, 'Presses Next', 'Appearance. Nothing is moved', 's5'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.12', 'Set up game library: the games of a console missing on the server', 'setup', '4.12', [
  ('Use helper', 0, 'Presses Use helper', 'Nothing moves yet. The helper\'s page opens. It says what goes each way: the ticked consoles to the handheld, and every game under Missing on server to the server', 's4.14'),
  ('Back', 0, 'Presses Back', 'Back at the page', 's4.5')]),
 ('s4.13', 'Set up game library: the highlight on Use helper', 'setup', '4.13', [
  ('Use helper', 0, 'Presses Use helper', 'Nothing moves yet. The helper\'s page opens. It says what goes each way: the ticked consoles to the handheld, and every game under Missing on server to the server', 's4.14'),
  ('Download', 0, 'Presses Download', 'The games of the ticked consoles are fetched in the app, over the network, and the helper is not needed for them', 's4.8'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.14', 'Set up game library: the helper\'s page', 'setup', '4.14', [
  ('?', 'Which way do games go?', [('both ways', 'Both arrows of the schematic carry the count and size of what goes that way', None), ('nothing is ticked', 'Only the arrow toward the server carries numbers', None), ('nothing is missing on the server', 'Only the arrow toward the handheld carries numbers', None)]),
  ('?', 'Helper open on the server\'s PC?', [('yes', 'The two find each other. The helper\'s window names the handheld and says "Ready"', 's4.21'), ('not yet', 'The strip says "Waiting for the helper". Nothing has to be typed or pressed here', None), ('open on another PC, or Windows was told no', 'The strip goes on saying "Waiting for the helper", and the helper\'s window "Waiting for a handheld"', 's4.20')]),
  ('?', 'Start pressed on the PC?', [('yes', 'Both steps get a tick, and the strip counts the games as they arrive, in both directions together', 's4.15'), ('not yet', 'The strip says "Waiting for the helper"', None)]),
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
  ('Change', 0, 'Presses Change', 'The folder browser opens. With another folder chosen, the page reads it', 's4.1'),
  ('Next', 0, 'Presses Next', 'Appearance', 's5'),
  ('Back', 0, 'Presses Back', 'The server step', 's3.2c')]),
 ('s4.19', 'Set up game library, opened from Settings', 'setup', '4.19', [
  ('Nintendo DS', 0, 'Presses A on a console under On your server', 'Its tile is ticked, and Download stands where Next is in setup', 's4.6'),
  ('Change', 0, 'Presses Change', 'The folder browser opens. With another folder chosen, the page reads and compares again', None),
  ('PlayStation', 1, 'Presses A on the console under Missing on server', 'That console\'s games that the server lacks, by name. Nothing is ticked there', 's4.12'),
  ('Use helper', 0, 'Presses Use helper', 'Nothing moves yet. The helper\'s page opens. It says what goes each way: the ticked consoles to the handheld, and every game under Missing on server to the server', 's4.14'),
  ('Back', 0, 'Presses Back', 'Settings, at "Games"', None)]),
 ('s4.20', 'PixelRelay Helper on the PC: no handheld yet', 'setup', '4.20', [
  ('?', 'A handheld called?', [('yes', 'The window names it and says "Connected". What goes each way stands in the two boxes', 's4.21'), ('not yet', 'The window waits. It says "Open Use helper on it"', None)]),
  ('?', 'Games folder found?', [('yes', 'The field says where it is', None), ('no', 'The field says "Not found". Start stays dim until a folder is chosen', None)]),
  ('Change', 0, 'Clicks Change', 'Windows\' own window for choosing a folder opens', None),
  ('Close', 0, 'Clicks Close', 'The helper closes. Nothing was moved', None)]),
 ('s4.21', 'PixelRelay Helper on the PC: ready', 'setup', '4.21', [
  ('Start', 0, 'Clicks Start', 'The games move, both ways in one run. The press is also the permission for the handheld the window names', 's4.22'),
  ('To this PC', 0, 'Clicks a box', 'Its tick is taken off, and nothing goes that way. Another click ticks it again. With neither ticked Start is dim', None),
  ('Change', 0, 'Clicks Change', 'Windows\' own window for choosing a folder opens', None),
  ('?', 'Room for what is ticked?', [('yes', 'The status is "Ready"', None), ('no', 'The status says "Not enough room" and on which side. Start is dim', None)]),
  ('Close', 0, 'Clicks Close', 'The helper closes. Nothing was moved, and the handheld\'s page waits again', 's4.14')]),
 ('s4.22', 'PixelRelay Helper on the PC: games moving', 'setup', '4.22', [
  ('Stop', 0, 'Clicks Stop', 'The move ends. The games that arrived whole stay. The status says "Stopped · 88 of 543 games", and Start is lit for what is left', None),
  ('?', 'A game that is there already?', [('yes', 'It is passed over and counted. No game is replaced or deleted', None), ('no', 'It is copied into its console\'s folder', None)]),
  ('?', 'Every game moved?', [('yes', 'The status says "Done · 543 games"', 's4.23'), ('handheld out of reach', 'The status says "Stopped" with how many. Start is lit once the handheld is back, for what is left', None)])]),
 ('s4.23', 'PixelRelay Helper on the PC: done', 'setup', '4.23', [
  ('?', 'Games copied to this PC?', [('yes', 'The app asks the server to look through its library. The saves of those games start to sync', None), ('no', 'Nothing more follows', None)]),
  ('Close', 0, 'Clicks Close', 'The helper closes. The handheld\'s page says Done', 's4.16')]),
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
])
