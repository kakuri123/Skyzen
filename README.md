# Skyzen

A client-side Fabric mod for Hypixel SkyBlock on Minecraft **26.2** and **26.3**.

**New in 1.12.0:** twice the cards. 63 new ones in seven new sets, nine of them secret, and **card packs** to rip open with shiny, rainbow, solid gold and void versions of your cards inside. Plus three jobs a day that pay in packs, and new covers for the binder. [More below](#new-in-1120).

![Opening a card pack](docs/packs.jpg)

**1.11.0:** you scratch the nucleus card yourself now. The geode comes up in the middle of your screen, you hold the drill, and the big one in the middle stays locked until the other six are open. [More below](#new-in-1110).

**1.10.0:** nucleus runs get their own scratch card, with a meter that shows whether the run paid for itself. Plus a version for Minecraft 26.3. [More below](#new-in-1100).

**1.9.0:** trophies are collectable cards now. There are 63 of them, each with its own picture, and a leather binder to keep them in (`/sz binder`). Your 18 best drops go in the back. [More below](#new-in-190).

![The trophy binder](docs/binder.jpg)

**1.8.0:** Diana. Your burrow pace, every chain you have going, how long since each rare mob, how lucky that makes you, what it paid, and a scratch card every 100 burrows. It can fill in your past events from Minecraft's own logs. Plus a new layout window for the HUD, and boxes that never cover each other. [More below](#new-in-180).

**1.7.0:** a new settings window with search, Kuudra helpers you can actually see, alerts only for drops that are worth something, a dragon wheel that waits for your loot instead of guessing, and Skyzen reads Hypixel's new icons. [More below](#new-in-170).

**1.5.0:** F7/M7 boss help: your class's terminals outlined in every Goldor section, a PY crush timer, Storm and Goldor timers, terminal times with bests and a P3 report card. [More below](#new-in-150).

**1.4.0:** a slot machine for Divan runs, drop cards, death recaps, trophies, Session Wrapped and a switch that turns everything off. Stonks only counts stocks Richard pays you now. [More below](#new-in-140).

- **Settings window**: type `/sz` and start typing to search every setting. Pages are grouped down the side: General, Money, Combat and Skills.
- **Fishing bite sound**: when "!!!" appears over your bobber, Skyzen plays a soft sound you pick (chimes, bubble pops, harp and more), as loud as you like, and it can mute Hypixel's own bite sound.
- **Rare catch alerts**: a big title, a sound and an alert-page notification for rare sea creatures (Jawbus, Thunder, Hydra and the rest), drops worth 1M or more (you pick how much), Diamond trophy fish and Great or Outstanding treasure.
- **Second-screen fishing alert**: a page for your other monitor that flashes red, beeps and can send a Windows notification on every bite. It can pop out as a small always-on-top window.
- **Flip alerts**: pairs with the Skyzen web page. New auction flips show in chat and above your hotbar. Press **O** to open the newest one.
- **Stock of Stonks tracker**: reads Richard's Stonks Auction, shows the profit for each tier, and keeps your profit for every round. It warns you before each round ends (5 minutes by default).
- **Zealot tracker**: kills from Hypixel's own Bestiary and Pity numbers (so bow and magic kills count), the Special Zealot pity meter, Summoning Eyes, and coins made per hour.
- **Gambling tracker**: dragons, Archfiend Dice and Divan runs, each with how many you've done, what you spent and what you made.
- **Skill tracker**: every skill's XP per hour, progress and time to the next level, from Hypixel's own numbers.
- **Profit tracker**: coins made per skill and overall (items you collect plus coins from kills), with coins per hour.
- **Icy Sinker counter**: counts your Icy Sinkers and the Frozen Steves each one took, and puts it in party chat.
- **Best chest finder**: remembers what's in the chests you open on your island and points out the most valuable one.
- **Sven T5 possessed wolf glow**: outlines whichever wolf the Packmaster Soul is in, through walls.
- **Slayer tracker**: a box with your boss's health, phase and time left, kill and spawn times with a personal best per boss, bosses and XP per hour, RNG meter, spawn and mini-boss alerts.
- **Mob highlighter**: your slayer boss, slayer mini-bosses, rare sea creatures, Diana's rare mobs and any names you add get an outline through walls, each in its own colour.
- **Item prices**: bazaar and lowest BIN on every tooltip, **V** in a chest or backpack says what it's all worth, `/sz price` looks anything up, `/sz value` prices your inventory.
- **Chat cleaner**: hides 19 kinds of spam (blocks in the way, ability damage, kill combo, other mods' `{"server":...}` lines and more), each on or off.
- **Alerts**: bazaar order filled, auction sold, outbid, server restarting, and an optional low-health warning.
- **Waypoints**: coordinates in party, guild or co-op chat become a beam of light with an arrow to it. `/sz wp share` sends yours.
- **Dungeon splits**: blood, boss and every Floor 7 phase timed, with your personal best for each split on each floor.
- **Pet box**, a **calculator** (`/sz calc 64*1.2m`) and **`/sz session`** for a summary of your whole session.
- **RNG meter odds**: your chance per boss with the meter's boost, bosses until it's guaranteed, the chance it drops on its own first, and how lucky you were when it comes.
- **Dry streaks and luck score**: every slayer drop tells you how many bosses it took and how rare that wait was; `/sz luck` scores your luck overall.
- **Pace ghost**: during a slayer fight, how far ahead or behind your best fight you are, live, with DPS, time to kill, the fight's health graph and a boss spawn countdown.
- **Etherwarp routes**: glowing boxes (through walls) on the next blocks of a route, numbers over them, an arrow under your crosshair, and speedrun-style lap splits. Record one by teleporting along it, or paste one from Skyblocker, Skytils or Coleweight.
- **Coin log**: every purse change with its reason (bazaar, auction, slayer quests, NPC, bank...), and `/sz coins` to see where your money went.
- **Trade chat price check**: the real price under "selling hyperion 900m" messages, and how far over or under it they're asking.
- **Goals**: `/sz goal coins 100m` (or bosses, XP, Zealots) with progress and when you'll get there.
- **Death spot**: a waypoint where you died.
- **Timers and alarms**: countdowns and set-time alarms on screen that alert you when they go off, and survive restarts.
- **Accessory colours**: Legendary-and-up accessories with no enrichment get their slot coloured, and accessories a recombobulator would power up get a gold bar, in every menu (the bag, the auction house, your inventory).
- **`/sz mp`**: your accessory bag summed up: magical power, which accessories need an enrichment, and which recombobulators give the most power per coin.
- **Upgrades left**: weapon and armour tooltips list the cheap upgrades still missing (recombobulator, Hot Potato and Fuming books, Art of War or Peace) and what finishing it costs.
- **Diana**: burrows an hour, chains, mobs since each rare one, luck, coins made, and scratch cards that scratch themselves off to show what your last 100 burrows were worth.
- **Trophy cards and a binder**: 126 collectable cards with their own pictures, from your first slayer boss to 50,000 burrows, plus promo cards that are only out on special days and nine secrets.
- **Card packs and daily jobs**: every new card and every job gets you a pack to rip open, with shinier versions of the cards you own inside.
- **Kuudra supplies**: every supply and fuel cell gets a box and a beam, green if no tentacle reaches it and red if one does. Empty drop-off piles are marked, then how far each is built. Tentacles get a ring showing how far they reach, and while you pick a supply up it tells you to STAND STILL or LOOK AWAY.
- **Kuudra slam zones and boss**: fills in the floor a tentacle is about to slam, shouts MOVE! when you're standing in it and marks the nearest safe floor. Kuudra is outlined with his health, and in the Infernal lair it says which way to turn when he comes up. Every phase is timed against your best for that tier.
- **Bazaar order watcher**: tells you when someone outbids your buy order or undercuts your sell offer, and by how much.
- **NPC pays more**: a green bar under items an NPC pays more for than the bazaar or auction house would.
- **Shop value**: in Bits, Copper, Motes, Pelts and North Stars shops, coins per point for every item, with the best three buys marked.
- **Drop guard**: the first Q on something valuable is held back; press again to really drop it.
- **Inventory full warning** and a reminder of what's in your stash.
- **HUD boxes** for flips, Stonks, Zealots, gambling, skills, profit, timers and your best chest that you can drag, resize, recolour or hide.

Skyzen never clicks, bids, buys or sells anything for you.

## What you need

- Minecraft 26.2 with **Fabric Loader 0.19.5 or newer**, or Minecraft 26.3 with **Fabric Loader 0.20.1 or newer**
- **Fabric API** for the same Minecraft version in your mods folder too

## Get the jar

Every update is built automatically on GitHub, so there's nothing to build yourself. Open the repo's **Releases** page (https://github.com/kakuri123/Skyzen/releases); the newest build is at the top. Under it there's a jar for each Minecraft version:

| Your Minecraft | Jar |
| --- | --- |
| 26.2 | `skyzen-<version>.jar` |
| 26.3 | `skyzen-<version>-mc26.3.jar` |

They have the same features. Put just the one for your version in that profile's mods folder; Fabric won't start the game with the wrong one.

### Building it yourself (optional)

You need **Java 25** (Temurin 25 JDK from https://adoptium.net). Open the folder that has `gradlew.bat` in it, click the address bar, paste this and press Enter:

```
cmd /k "gradlew.bat build && explorer build\libs"
```

The first build downloads Minecraft and Fabric, so it takes a few minutes. When it says **BUILD SUCCESSFUL**, a folder opens with the jar in it. That's the 26.2 one; for 26.3 put `-Pmc=26.3` after `build`.

## Install

Copy the Skyzen jar and Fabric API into your mods folder, and **delete the old Skyzen jar**. The version in the bottom left of `/sz` tells you which one is running. For the normal launcher, press Windows+R and type `%appdata%\.minecraft\mods`. For Prism, Modrinth or CurseForge, use that profile's own mods folder.

If you used Flip Finder Link before, delete `flipfinder-link-*.jar`. Skyzen replaces it and takes over your settings and Stonks history.

## New in 1.12.0

### 63 more cards

- **126 cards** now, in fourteen sets of nine. The new sets are **Bounties** (every slayer boss), **Dragon's Nest** (all seven dragons), **Deep End** (sea creatures and trophy fish), **The Hollows** (nucleus runs), **The Grind** (skills, days in a row, time played), **Money Moves** (bazaar, auctions, Stonks) and **Secrets**.
- Anything Skyzen already knew about you counts straight away. New counts, like sea creatures and days in a row, start from this version.
- The **Secrets** page only shows a hint for each card until you've found it. No, they're not explained here.
- Completionist needs every card except promos and secrets.

### Card packs (`/sz packs`)

- You get a pack for **every card you unlock**, including all the ones you already had, and a **golden pack** for every set you finish.
- **Rip it open yourself**: hold left click and drag across the top. The light that comes out gives a little away. Three cards come out face down; click them to turn them over. Space does it all for you.
- Inside are three of the cards you own, and each can have a finish. The best one you've pulled is the one in your binder:

| Finish | Chance for each card | In a golden pack |
| --- | --- | --- |
| Shiny | 1 in 8 | at least |
| Rainbow | 1 in 30 | 1 in 10 |
| Solid gold | 1 in 120 | 1 in 40 |
| Void | 1 in 600 | 1 in 200 |

- The last card in a pack is always Shiny or better, and a Rainbow or better is never more than 20 packs away. Ten cards you didn't need make another pack.
- It's all yours and all free: nothing here touches your coins or your SkyBlock items. `/sz packs test` opens a pack that isn't kept.

### Daily jobs

- Three small jobs a day, picked from what you actually play: burrows while Diana is mayor, slayer bosses, profit, Zealots, sea creatures, dragons, Divan runs, dungeons, Kuudra or time played.
- Each pays a pack, and all three pay a golden one. Don't like one? Swap it, once each. They're next to the packs, and you can switch them off in `/sz` → Skyzen.

### New binder covers

- Ten colours of leather. They unlock as you collect cards; pick one from the swatches under the first page.
- The back of the binder keeps your **27** best drops now, up from 18.

## New in 1.11.0

### Scratch it yourself

![Scratching a geode](docs/scratch.png)

- After a nucleus run the geode comes up in the middle of your screen and **your mouse is the drill**. Hold left click and rub the crystals off. Clear enough of one and the rest falls away.
- The **middle one is locked** until the other six are open, so your best find is always last.
- It waits if you've got something else open (chat, your inventory) or something is hitting you, and comes up when you're clear.
- **Space** lets the drill do the rest in front of you. **Esc** puts the card to the side, where it finishes by itself, so you never miss your loot.
- Rather watch? Turn off **Scratch it yourself** in `/sz` → Gambling and it drills itself at the side like before.
- Skyzen's "Divan run" line in chat waits until you've finished the card (or the reels have stopped), so it doesn't give the ending away.

## New in 1.10.0

### Nucleus scratch cards (`/sz nucleus`)

![A jackpot on the nucleus scratch card](docs/nucleus.png)

- After every Crystal Nucleus run a **cracked geode** slides in with seven crystal seals, one for each gemstone in the Crystal Hollows. A **drill** grinds them off (you hold it, since 1.11.0), and your most valuable find is in the middle, last. If the middle one starts glowing, there's something good under it.
- A **meter** counts up what you've found against **what the run cost** (Jungle Key, Precursor Apparatus or its parts, Goblin Egg), then says how much you made or how far short you were.
- Rare finds show their odds, like "Quick Claw: 1 in 362 runs".
- It keeps your average, and stamps runs that paid off, your best run yet and jackpots (10M+ profit, a single find worth 5M+, or a Divan's Alloy).
- **You choose** in `/sz` → Gambling → **After a Divan run**: scratch card (the default), slot machine, take turns, or nothing.
- `/sz nucleus` shows a test card.

### Also

- **Minecraft 26.3**: there's a jar for it now, with everything the 26.2 one has. Every update from here on comes for both.
- Enchanted books from the loot bundle (Lapidary I, Fortune IV) count towards your profit now, and "+800 HOTM Exp" is no longer mistaken for an item.
- **Pull the Lever** and **Jackpot!** can be unlocked on the scratch card as well as the slot machine.

## New in 1.9.0

### Trophy cards

- Every trophy is a **collectable card** with its own picture. There are **63**, up from 22, in seven sets of nine: Casino, Myths, The Hunt, Raids, Fortune, Oddities and Promos.
- Cards are Bronze, Silver, Gold or **Diamond**. Silver and up catch the light; Diamond and Promo cards are holographic.
- When you unlock one it drops in at the top right and its picture **develops like an instant photo**. Then a little binder comes out and collects it. It waits its turn if the loot wheel, slot machine, a drop card or a scratch card is going.
- **Anything Skyzen already counted for you counts.** Burrows, Zealots, slayer bosses and best times from before 1.9.0 unlock their cards straight away. If a lot come at once you get one note for the lot.
- **Promo cards** are only out on special days: Christmas Day, New Year's Day, Valentine's Day, April Fools' Day, SkyBlock's birthday (11 June), Halloween, any Friday the 13th, a real full moon, and 11:11. They go by your PC's clock, and you don't need them for Completionist.

### The binder (`/sz binder`)

- A leather ring binder with a page of nine pockets for each set. Pages turn; use the tabs, the arrow keys, the scroll wheel or the arrows at the bottom.
- Cards you haven't seen yet are marked **NEW** and develop in front of you. Tabs with new cards on them have a red dot.
- **Click a card** to take it out for a closer look. It tilts and catches the light as you move the mouse, and the arrow keys go through the rest.
- Cards you don't have yet are dark, but you can see what they are, how to get them and how far along you are.
- **Inside the cover**: your total, how many of each tier, your newest card and the three you're closest to.
- **Best pulls**: the last two pages keep your 18 most valuable drops as cards, dearest first, from now on.
- `/sz binder raids` (or any set, or `pulls`) opens it at that page. There's a button in `/sz` → Skyzen, and a key you can set in Options > Controls > Key Binds > Skyzen.

## New in 1.8.0

### Diana (`/sz diana`)

It doesn't point at burrows (other mods do that well). It keeps score, from Hypixel's own chat lines:

- **The box**: burrows an hour over the last 10 minutes and your best ever, every chain on the go ("8/10 · 4/10 · 3/10"), how many mobs since your last Inquisitor, Sphinx, Manticore and King Minos, and what the event has made you. The bar next to each mob is how many players in a hundred would have dug one up by now; it isn't a countdown, every dig has the same chance.
- **`/sz diana`**: this event and all of them, with how many of each rare mob you got against how many to expect, and how lucky that is. Odds are for a Mythic Griffin; set **Your Tracking** in `/sz` → Diana to match yours.
- **Scratch cards**: every 100 burrows (or 50, 250, or never) a ticket slides in and a coin scratches off nine squares: coins, treasure, rare mobs, drops. The prize at the bottom is what those burrows were really worth, stamped if it's your best yet. `/sz diana card` scratches a made-up one.
- **Fill in your past events**: `/sz diana import` (or the button in `/sz` → Diana) reads the logs Minecraft keeps in this profile's `logs` folder and works out your earlier events. It only reads them, on your PC.

### HUD layout (`/sz hud`)

- Pick a situation along the bottom (Slayer, Diana, The End, Kuudra, Dungeons, Routes) and you see just the boxes you'd have up then, instead of all of them in a pile.
- Boxes snap to the edges and to each other, with a line showing what they lined up with (hold Shift not to). Arrow keys nudge the one you clicked.
- **Tidy up** lays everything out without overlaps. **Reset** puts every box back and tidies.
- **Keep apart** (on by default): in game, a box that would cover another slides down until it's clear.

### Also

- The HUD works out what to show 20 times a second instead of every frame, so it costs less at high FPS.
- Slot machine labels stay inside their reels, and prices in the trillions read "1.46T" rather than "1460B".
- Three new trophies: **Scratch That Itch**, **Greek Gift** (a card worth 10M+) and **Myth Buster** (dig up a Manticore or King Minos). Session Wrapped has a Diana slide.

## New in 1.7.0

### Settings window

- **Search**: open `/sz` and type. It looks through every setting and command on every page and forgives a typo ("kudra", "whele"). Click a heading to open its page; Esc clears the search, then closes the window.
- Pages are grouped, settings sit on cards under headings, long lists open as a drop-down (right-click still goes to the next one), and clicking anywhere on a row flips its switch.

### Kuudra

- Everything used to be drawn with particles, which Minecraft skips on Minimal and never draws past 32 blocks. It's all proper boxes, beams and labels now, and they show through walls. Waypoints and the best chest use them too.
- Supplies and fuel cells, drop-off piles, build progress, slam floors, safe spots, Kuudra's outline and health, and which way he came up in the lair. Each has its own switch in `/sz` → Kuudra.
- The tier is read from the sidebar and from "entered Kuudra's Hollow, Infernal Tier!", so times and bests are kept per tier again. Bests saved without a tier were a mix of all of them, so those are gone.
- If another mod hides Elle's lines, the run is picked up from the supplies themselves.

### Drops

- Titles, sounds, the alert page and drop cards only go off for drops worth enough: **Alert for drops worth** in `/sz` → Drops, 1M+ to start with. Griffin Feathers, shark teeth and potatoes stay quiet, whatever Hypixel calls them.
- Something nobody sells only counts if it's CRAZY RARE, INSANE or RNGESUS, or a Legendary pet.
- "X after N bosses" only comes for your slayer's own rare drops.

### Dragon loot wheel

- It doesn't guess any more. Loot takes 10 to 30 seconds to turn up, so the wheel shrinks into the corner and waits, then comes back for a proper spin when your drop is there. If nothing shows up by the next egg it goes away without making something up.
- Only this dragon's own fragments and armour count, so sacrifices, leftovers and crafted armour can't fool it. The Protector dragon gives Holy loot.

### Also

- Hypixel swapped its symbols for icons from its own resource pack. That broke your area, dungeon floor, health warnings, treasure catches and more; Skyzen understands them now.
- Fixed for Hypixel's newer wording: filled bazaar orders, slayer mini-bosses, trophy fish.
- `/sz check` lists what Skyzen can read right now, for when something seems dead.
- It says in chat when a newer Skyzen is out (switch it off in `/sz` → Skyzen). It only tells you; it never downloads anything.

## New in 1.6.0

### Dragon loot wheel fixes

- **Reads your drop properly.** It now checks each item's ID, then its own name, then the tag floating over it (even if the tag has drifted a few blocks off the item). Fragments drop together with the rest of your loot, so when fragments turn up and nothing else does within a couple of seconds, it lands on Fragments straight away instead of spinning for 15 seconds first.
- **No second spin.** If it does land on Fragments and you then pick up your real drop, the wheel glides round to the right slice ("ACTUALLY...") instead of spinning all over again.
- **Spin length** (`/sz` → Gambling): Quick, Normal or Long.
- **Hide loot on the ground** (on by default): everything that drops after the dragon dies, and the name tags over it, stays invisible until you pick it up, so the wheel gets to tell you. It shows again after 2 minutes if you leave it there.
- A dropped pet has to be level 1, so someone's levelled Ender Dragon pet walking past can't fool it.

### `/sz dragons`

Your last dragon fights: dragon type, your place, eyes, weight and what you got (with its price), plus a count of every drop all-time.

### Player notes (`/sz note <player> <text>`)

Leave yourself a note on anyone ("carried hard", "left at Maxor"). When they join your party or Party Finder group, or you join theirs, Skyzen shows your note with a little bell. `/sz note <player>` shows it, `/sz note <player> clear` removes it, `/sz notes` lists them all.

### Bedtime reminder (`/sz bedtime 1h` or `/sz bedtime 01:30`)

When it's time, a little night sky slides in with how long you've played, then your Session Wrapped plays. Still on 15 minutes later? One more nudge. `/sz bedtime off` cancels it.

## New in 1.5.0

### F7 / M7 boss help (`/sz p3`, `/sz` → Dungeons)

- **Terminal plan.** Skyzen reads your class from the tab list (or you pick it) and outlines the terminals, levers and device that are yours in the Goldor section you're in, with a label on each ("★ Terminal 2", "★ Lights On") in your class colour, through walls. Each one drops off the moment it's done, by you or anyone else. It follows the M7 Guides community plan; pick **Everything** to outline every task in the section instead. `/sz p3` lists your jobs in all four sections.
- **PY crush timer.** When Storm says "ENERGY HEED MY CALL!" (or "THUNDER LET ME BE YOUR CATALYST!"), a big countdown with a draining bar shows when to crush him under the purple pillar, beeping on the last two seconds and flashing **CRUSH!**.
- **Boss box.** During Storm: the pad tick, lightning and the PY countdown. After Storm: when terminals open. During P3: the section, terminals, levers, device and gate, Goldor's death tick, and your jobs with a tick on each one done. Timers count server ticks, so lag doesn't throw them off.
- **Terminal times.** Every terminal you do is timed from the moment its menu opens, with a best for each kind (numbers, colours, starts with, panes, rubix, melody).
- **P3 report card.** When the Core opens, a card shows each section's time against your best, your P3 time and PB, and who did how many terminals, levers and devices (with their class), the top one crowned. Your terminal average and fastest are at the bottom.
- Two new trophies: **Terminal Velocity** (a terminal under 2 seconds) and **Carry** (top of the P3 report card).

`/sz p3 test` shows a sample report card and PY timer.

## New in 1.4.0

### Turn everything off (`/sz` → Skyzen)

One switch at the top of the first tab. While it's on Skyzen draws nothing, plays nothing, colours nothing, outlines nothing and leaves chat alone. `/sz` and the settings window still open, so you can turn it back on. The window's header says **EVERYTHING OFF** while it is.

### Divan slot machine (`/sz slots`)

Pick it in `/sz` → Gambling → **After a Divan run** (or have it take turns with the scratch card). Your Crystal Nucleus loot is spun on a three-reel slot machine. The reels drop in, spin with your bundle's items on them and stop one by one on the three most valuable things you got. The payout counts up, then the run's profit or loss. Big runs (10M+ profit, a 5M+ item or a Divan's Alloy) are a **JACKPOT**: flashing lights, a fanfare and gold coins raining down the screen. It uses the loot wheel's position and size settings.

### Drop cards (`/sz card`)

Rare drops worth enough (1M+ by default) are dealt to you as a trading card. It flies in face down, charges up in the drop's rarity colour, then flips to show the item, what it's worth, your Magic Find and how many of it you've found. 1M+ drops come out as **foil** cards and 10M+ as **holographic** ones with a rainbow frame and sheen. Every card has a serial number, so your hundredth card says No. 0100. The usual rare-drop title stays out of the way when a card is coming.

### Death recap (`/sz deaths`)

When you die a card slides in with what killed you, your health over the last 12 seconds as a graph (the biggest hit marked on it), how long you lasted from full health and how many coins you lost. `/sz deaths` lists the session's deaths and your **nemesis**, whatever killed you most. `/sz deaths test` shows a sample.

### Trophies (`/sz binder`)

126 collectable cards for things that happen while you play: a jackpot on the slot machine, a holo drop card, a rare drop on the dragon wheel, 50,000 burrows, a new Kuudra best, a mythic sea creature, a 100M session, playing at 3am, dying from full health in under a second, and more. See [Trophy cards](#trophy-cards) and [The binder](#the-binder-sz-binder). `/sz trophies list` puts them all in chat.

### Session Wrapped (`/sz wrapped`)

Your session as story slides: time played, coins made, best drop, bosses, Zealots, sea creatures, slot spins, deaths and trophies, ending with the SkyBlock persona the session earned you (The High Roller, The Slayer, The Angler, The Tycoon...). `/sz wrapped` again closes it.

## Settings (`/sz`)

| Page | What's there |
| --- | --- |
| Skyzen | **Turn everything off**, update notes, check what Skyzen can read, death recap and a test, new card notes, the trophy binder, card packs, daily jobs, Session Wrapped |
| HUD | **Move boxes**, keep boxes apart, background strength, accent colour, flip and Stonks boxes |
| Alerts | Bazaar orders (filled, outbid, box), auctions, server restart, low health, their sound |
| Chat | Chat cleaner, and every kind of spam it can hide |
| Timers | Timer box, sound, alert page, quick timer, your next 5 timers |
| Flips | Chat alerts, alert sound, hotbar line, your open key, link status, open the web page |
| Stonks | Which price to use, round-ending warning, totals, history |
| Drops | Rare drop alerts (off, while fishing, always), **what a drop must be worth**, title, sound, loudness, drop cards, your best pulls |
| Gambling | Dragon loot wheel (spin length, hide loot, ticking, position, size, test), what a Divan run shows (scratch card, slot machine, take turns, nothing), scratching the card yourself, dragon / dice / Divan tracker |
| Items | Prices on tooltips, NPC pays more, shop value, upgrades left, accessory colours, drop guard, inventory, trade prices, coin log, goals |
| Chests | Remember chests, best chest box, beam on it |
| Slayer | Slayer box, kill times, spawn and mini-boss alerts, RNG meter odds, Sven's possessed wolf, sessions and bests |
| Mobs | Outlines for your boss, mini-bosses, sea creatures, Diana mobs and your own list, each with a colour |
| Zealots | Zealot box, profit, Special Zealot alert, pity, totals |
| Diana | Tracker, box, Your Tracking, scratch cards and a test one, fill in past events |
| Dungeons | Run splits, and F7/M7 help: terminal plan, PY timer, boss box, P3 report |
| Kuudra | Box and times, supplies and fuel cells, piles, tentacle reach, pickup guard, safe spots, slam zones, boss outline, which way he came up |
| Fishing | Bite sound, which one, **loudness** (5% to 300%), pitch, mute Hypixel's sound, REEL! flash, rare catches, Icy Sinkers |
| Skills | Skill box, XP per hour, level-up alert, profit per skill, pet box |
| Routes | Etherwarp routes, and waypoints from chat |
| Commands | Everything you can type |

Changes save straight away to `config/skyzen.json`. You can also bind a key to open the window in Options > Controls > Key Binds > Skyzen.

### Fishing bite sound

- Pick from **Soft chime** (the default), Bubble pop, Amethyst, Xylophone, Harp, Flute, Bell, Splash, Retro, XP ding, Level up, Pling (loud) or Fanfare. Most are short two- or three-note tunes rather than one sharp blast. The sound plays when you choose it, so you can hear it straight away.
- **Loudness** goes from 5% to 300%. 100% is normal, and your Minecraft master volume still applies. Minecraft won't play a single sound above 100%, so above that Skyzen plays 2 or 3 copies together, each at an even share (150% is 2 copies at 75%). When you let go of the slider it plays the sound at the new loudness.
- **Alert loudness** (`/sz` → Fishing and Drops) is a separate slider for rare catches, the Stonks warning and big gambling wins.
- **Mute Hypixel's bite sound**: Skyzen works out which sound Hypixel plays from your first 2 bites, then mutes only that sound, and only near your bobber while you're fishing. If it picks the wrong one, press **Forget** and catch 2 more fish.
- `/sz fishing` plays your bite sound.
- Updating from an older Skyzen moves you onto Soft chime at 100% once, because the old sound list was different.

### Rare catch alerts (`/sz` → Fishing and Drops)

Skyzen reads Hypixel's chat messages and alerts you when something worth knowing about happens:

| Setting | Default | What it catches |
| --- | --- | --- |
| Rare sea creatures | Legendary and up | 86 sea creatures, recognised by their spawn message: Lord Jawbus, Thunder, Water Hydra, Titanoboa, Ragnarok, Reindrake and so on. Choose Mythic only, Legendary, Epic or Rare and up |
| Rare drop alerts (Drops page) | While fishing | "While fishing" means your rod was out in the last 5 minutes. Only drops worth **Alert for drops worth** (1M+) or more |
| Trophy fish | Diamond | Or Gold and up, or Silver and up |
| Great / Outstanding catch | On | Big fishing treasure |
| Double hook | Off | Two creatures on one catch |
| Icy Sinker counter | On | Counts Icy Sinkers and Frozen Steves (see below) |
| Sinker to party chat | Automatically | Or Click to send, or Off |

Each alert shows the name big in the middle of your screen in its rarity colour and plays a sound (Fanfare by default, which is different from the bite sound). It also goes to the alert page. There it stays in a "Rare catches" list until you dismiss it, and Legendary and Mythic notifications stay on screen until you click them. `/sz rare` sends a test alert.

The creature list is in `assets/skyzen/sea_creatures.json`. If Hypixel adds new sea creatures, they need adding there.

### Icy Sinker counter (`/sz sinkers`)

Frozen Steve (fished in Jerry's Workshop) drops an Icy Sinker 4% of the time. Skyzen counts every Frozen Steve you catch (a double hook counts as two) and every Icy Sinker you get.

- When one drops you get a chat line like **Icy Sinker #6! Took 31 Frozen Steves, 2 this session**, and the same text goes to party chat.
- **Sinker to party chat** in `/sz` → Fishing: **Automatically** (default), **Click to send** (a green [Send to party] button on the chat line) or **Off**.
- It counts the drop message, or the sinker turning up in your inventory right after a Frozen Steve if there's no message, never both.
- `/sz sinkers` shows your total, this session and Frozen Steves since the last one. `/sz sinkers pc` sends your count to party chat any time. `/sz sinkers set 12` sets the total if you had some before. `/sz sinkers reset` clears the Frozen Steve count (the total stays).
- The total and the Frozen Steve count are saved, so they carry on after a restart.

### Second-screen fishing alert (`/sz alerts`)

For when you're watching something on your other monitor while you fish.

1. Type `/sz alerts`, or press **Open page** next to "Second-screen alert" in `/sz` → Fishing. A page opens in your browser.
2. Press **Turn on sound and notifications** once. Browsers only play sounds after you click on the page.
3. Choose one:
   - Drag the page to your other monitor.
   - Press **Pop out (always on top)** in Chrome or Edge. That gives you a small floating window that stays on top of everything, even full-screen video, and you can drag it to any corner.
4. It turns green when your rod is out. When "!!!" appears it flashes red, beeps and (if you allow it) shows a Windows notification.

The sound plays through the browser, so you hear it over your anime even if Minecraft is quiet. Pick from Soft chime, Water drop, Marimba, Glass ding, Pluck, Soft beep, Rising chime, Fanfare, Classic beep or Alarm. There are separate sliders for the **bite volume** and the **alert volume** (rare catches, Special Zealots, gambling, Stonks), and both show a percentage. The sliders follow your ears, so 50% sounds about half as loud. **Extra loud** is for when your video is loud: it raises the whole sound, and a limiter keeps it from crackling or distorting. It keeps working when the page is in a background tab. Windows' "Do not disturb" can hide notifications during full-screen video; the pop-out and the beep still work.

Skyzen only tells you a fish is biting. You still click back into Minecraft and reel in yourself. Auto-reeling is a macro, and Hypixel bans for that.

### Stock of Stonks

While Diaz has **Stock Exchange**, Richard runs a Stonks Auction every SkyBlock month. Where your bid places decides your stocks: top 100 get 25, top 500 get 15, top 1,000 get 10, top 2,500 get 5, top 5,000 get 2, and everyone else gets 1.

- Open Richard's **Stonks Auction** menu after you bid and your round is saved.
- Hover the Stonks Auction item to see the profit for each tier at today's price.
- When stocks land in your inventory after a round, Skyzen logs them. `/sz stonks got <number>` fixes it if it's wrong.
- Only stocks that arrive while Richard's Stonks Auction menu is open (or in the 20 seconds after you close it) count. Buying stocks on the bazaar, cancelling a sell offer or taking them out of a chest doesn't add to your profit any more.

#### Round-ending warning

5 minutes before a round ends (change it in `/sz` → Stonks), Skyzen shows **Stonks Auction: 5 min left** in big letters, plays a bell and puts a line in chat. The line says either that you haven't bid yet, or what your bid is and which tier it was in. Bids go up near the end, so it reminds you to check Richard's menu. It warns once per round.

- It knows when a round ends even if you never open Richard's menu: rounds end when a SkyBlock month ends (every 10h 20m), and Skyzen checks the mayor every 30 minutes to see whether Diaz has Stock Exchange. If you do open the menu, it uses the exact time shown there.
- It also goes to the alert page (`/sz alerts`) as an "Alerts" card with its own sound, and a Windows notification that stays until you click it. In the last 15 minutes the page counts down.
- The Stonks HUD box turns the time red during the warning and shows seconds in the last 15 minutes.
- `/sz stonks test` sends a test warning.

### Zealot tracker (`/sz zealot`)

Kills are read from Hypixel's own numbers in your tab list, not from hits, so bow, magic and anything else counts.

1. Type `/widget` (Hypixel's tab list settings) and turn on **Bestiary**, **Pity**, or both.
2. Go to the End. The Zealot box shows up by itself.

- **Bestiary** (" Zealot 30: 4,003/5,000" and " Zealot Bruiser 12: 302/400"): every time the number goes up, those are your kills.
- **Pity** (" Special Zealots: 312/400"): Hypixel's own Special Zealot pity meter. 400 Zealot or Zealot Bruiser kills guarantee a Special Zealot, and it goes back to 0 when you get one. The box shows it with a bar. If your Zealot Bestiary is maxed it only says MAX, so the Pity line does the counting.
- When both are on, Skyzen uses whichever has counted more, so a widget that updates a moment late isn't counted twice. Jumps of more than 60 at once (logging in, switching profile) are ignored.
- "A special Zealot has spawned nearby!" counts a Summoning Eye (you always get it, whoever kills it). You get a chat line with how many kills it took and your average, and it shows on the alert page.
- **Average per eye** (`/sz` → Zealots): **All time** is all your kills ÷ all your eyes. **Last 50 eyes** averages just your recent ones.
- **All-time totals**: your total Summoning Eyes (Special Zealots) and Zealot kills, including everything from before you installed Skyzen. Open your Bestiary once (`/be` → The End → Zealot) and Skyzen reads the real numbers from that page, then keeps counting from there. Open it again any time to resync. Until then, the all-time average uses what Skyzen has counted itself.
- **Profit tracker**: Summoning Eyes at the bazaar price, plus Ender Pearls and other Zealot drops you pick up or that go into your sacks. It shows coins per hour once you've been going for 5 minutes.
- `/sz zealot` shows everything, including kills per eye for your last 8 eyes. `/sz zealot reset` restarts the session (per-hour) numbers. `/sz zealot clear confirm` wipes it all.

### Gambling tracker (`/sz gamble`)

Each one shows how many you've done, coins spent, coins made, and your profit.

| What | Spent | Done | Made |
| --- | --- | --- | --- |
| **Dragons** | Summoning Eyes you place ("You placed a Summoning Eye!"). Eyes you take back are refunded | A dragon you put eyes into dies ("SUPERIOR DRAGON DOWN!") | Dragon loot you pick up in the next 90 seconds: fragments, Aspect of the Dragons, armour, Ender Dragon pet, Claw, Horn, pearls, including what goes into your sacks |
| **Archfiend Dice** | Your purse dropping by exactly 666,666 (High Class: 6,666,666), plus the dice itself when a 6 or 7 uses it up | Each roll | 15M (High Class: 100M) on a 6, and the Archfiend Dye on a 7 |
| **Divan runs** (Crystal Nucleus) | A Jungle Key, a Precursor Apparatus or its 6 parts (whichever is cheaper) and a Goblin Egg per run | Each Crystal Nucleus loot bundle | Everything in the loot bundle (Divan Fragments, Divan's Alloy, gemstones and so on). Powder isn't counted |

- After each dragon and each Divan run you get a chat line with what you spent, what you got and the profit.
- Big wins (a 6 or 7 on the dice, Divan's Alloy, Aspect of the Dragons, an Ender Dragon pet) show big on screen and on the alert page.
- Items are valued at the bazaar price (sell offer or instant sell, your choice), or the lowest BIN for auction items.
- `/sz gamble` shows the totals, which dragons you've had, your dice rolls and your best result for each. `/sz gamble clear confirm` resets it.

### Sven Packmaster T5: possessed wolf glow (`/sz sven`)

In tier 5 the boss's soul (**Packmaster Soul**) jumps into its wolves (Warrior, Ranger, Howling, Explosive). Skyzen gives the possessed one Minecraft's glowing outline, seen through walls, in the colour you pick.

- Why it matters: kill the possessed wolf and the boss comes out **Vulnerable (5s)**; kill the others instead and it comes out **Vulnerable (5s) Protected (80%)**.
- How it knows (worked out from a recorded fight): while the soul is in a wolf, Hypixel turns the boss's own wolf invisible and keeps it right on top of that wolf. Skyzen remembers which wolf is your boss (the one under the "Packmaster Soul" tag with your "<name>'s SLAYER BOSS" tag) and, when it goes invisible, glows the live minion it's sitting in. Downed wolves (0/4M) are skipped, and nothing glows while the boss is in its own body.
- Settings in `/sz` → Slayer: **Possessed wolf glow** on/off, **Glow colour** (red, gold, aqua, purple, green, white), **Only my boss** (on by default; turn it off to also glow other players' bosses near you), what's possessed now, **Glow test** and **Record a fight**.
- `/sz glow` makes the nearest mob glow for 10 seconds, to check the glow works with your other mods.
- `/sz record` saves 3 minutes (or `/sz record 60` for 60 seconds) of what's around you to `.minecraft/config/skyzen/records/`: chat, titles, the sidebar, and every mob and name tag near you as they appear, change and move. Handy if Hypixel changes the boss and the glow needs updating. `/sz record stop` ends it early. It only reads; nothing is sent.

### Slayer tracker (`/sz slayer`)

Works for every slayer. Skyzen finds your boss by the "Spawned by: you" tag over it (on the T5 Sven alpha, "you's SLAYER BOSS") and fills in a HUD box:

- Your boss's name, health and a health bar, the extra words on its timer tag (like **Vulnerable (5s) Protected (80%)**), how long you've been fighting and the time left. On T5 Sven it also shows which wolf is possessed. When a T5 boss has helpers with your tag too (Sven's four wolves), the boss is the tag with the most health.
- **Kill times**: from the moment your boss appears to "SLAYER QUEST COMPLETE!" (or "NICE! SLAYER BOSS SLAIN!"), with how long the boss took to spawn. Your best time per boss and tier is kept (`Sven Packmaster V`), and a chat line tells you the time and whether it's a new PB. You can send it to party chat too (off by default).
- **This session**: bosses killed and per hour, average kill time, slayer XP and XP per hour (from Hypixel's "Next LVL in" line, or the RNG meter once you're maxed), failed quests, and your RNG meter.
- **Alerts**: a title and sound when your boss spawns and when a slayer mini-boss spawns.
- **Profit**: drops while you're doing slayer go into their own "Slayer" line of the profit tracker, with coins per hour.
- Tested by playing your recorded T5 fight back through it: boss spotted 4 seconds in, killed in 39.3s, RNG meter 519,547.
- `/sz slayer` shows everything, `reset` starts the session again, `pbs clear` forgets your bests.

### RNG meter odds (`/sz rng`)

Open a slayer's **RNG Meter** menu once (from Maddox or `/rng`). Skyzen reads every drop's odds, the XP each one needs, and which one you've selected. Then, after every boss:

- **Chance per boss right now**: the menu's odds × (1 + 2 × how full the meter is). Hypixel's rule is that the selected drop's chance "increases linearly up to 3x" as the meter fills, so it's 1× when empty, 2× at half and 3× at full. The menu shows the boosted chance too, and Skyzen's number matches it.
- **Guaranteed in N bosses**: XP still needed ÷ the XP a boss gives you (measured from the meter, so your buffs count). The boss after the meter fills always drops it.
- **Chance it drops on its own before then**, adding up each boss's chance as the meter climbs.
- **Expected bosses** until you get it, with the boost and the guarantee both counted.
- A line in chat after each boss (you can turn it off), two lines in the slayer box, and the full breakdown in `/sz rng` (or `/sz rng sven`).
- **When it comes**: "RNG METER! Overflux Capacitor at 42% of the meter · only 3.1% get it this soon".
- If the menu's odds don't already include your Magic Find, add it with `/sz rng mf 150` (or the slider). Leave it at 0 otherwise.
- Changing your drop in chat ("You set your ... RNG Meter to drop ...") switches the odds straight away. XP needed comes from the menu, or from NEU's table until you've opened it.

### Dry streaks and luck (`/sz luck`)

- Every slayer drop gets a chat line: "Furball after 302 bosses · 1 in 200 · 78% would have had it by now". That's how many bosses since your last one, and how rare that wait was (using the odds from the RNG meter menu).
- `/sz rng` lists each drop with how many bosses since you last had it and the chance of going that long without it.
- `/sz luck` adds it all up: the drops you've had against the drops you should have had over the bosses Skyzen has counted. 100% is exactly average. It also names your most overdue drop.

### Pace ghost, DPS and spawn ETA

Like a speedrun ghost for slayer bosses:

- Every half second of a fight Skyzen notes the boss's health. Your fastest kill's health curve is saved for each boss and tier.
- During the next fight the slayer box tells you **how far ahead or behind your best fight you are right now** ("1.4s ahead of your PB"). It works this out from when your best fight had the boss at the same health.
- **DPS** over the last few seconds and **when it'll die** at that rate.
- After the kill, the chat line and the box show the **fight's health curve** as a little graph (`█▇▆▅▃▂▁`), so you can see where it stalled.
- While you grind for a spawn, the box shows **when the boss will spawn**, from how fast the sidebar's Combat XP is filling ("boss in ~35s (71%)").

### Etherwarp routes (`/sz route`)

For foraging tree routes on Galatea, mining routes, anything you go round:

- **The next block** gets a green glowing box you can see through walls from far away, and the one after it a blue one, with their numbers floating over them. An **arrow and distance** sit just under your crosshair. Get within 3 blocks (you can change that) and the next one lights up.
- **Laps are timed like a speedrun**: the clock starts at point 1, there's a split at every point against your best lap ("Split -0.8s vs PB"), and you get a chat line at the end of each lap with a new PB when you beat it.
- **Record one** by teleporting along it: `/sz route record Figs`, then etherwarp (or AOTV/AOTE) to each spot. Every teleport adds the block you land on. `/sz route add` adds where you stand, `/sz route undo` takes the last one off, and `/sz route stop` saves it and turns it on.
- **Paste one** others have shared: copy it, then `/sz route import Figs` (or **Import** in `/sz` → Routes). Skyblocker, Skytils and Coleweight formats all work. `/sz route export` copies yours in Coleweight format, which Skyblocker and route sites read.
- A route only shows on the island you made or imported it on. `/sz route load <name>`, `off`, `skip`, `back`, `restart`, `delete <name>`, and `/sz route` lists them with their PB laps.
- How it draws: the boxes are invisible shulkers (a 1×1×1 box) that exist only on your screen, given Minecraft's glowing outline. You can't hit, click or bump into them, so etherwarps and clicks go straight through to the block. The server never knows about them.

**Built-in foraging routes.** No need to record your own: `/sz route presets` lists them and `/sz route preset <name>` turns one on (or pick one in `/sz` → Routes → **Built-in route** and click **Load**). All four are for Galatea and only show there:

| Route | By | Points | Notes |
|---|---|---|---|
| Fig (simple) | M2AT | 22 | 22 fig trees, no big figs. The most used fig route |
| Fig (etherwarp) | scripttkittyy | 28 | M2AT's route with spots moved for etherwarping, plus some big trees |
| Fig (small) | Kassumi_ | 13 | The plateau and beacon area. No etherwarp needed, just AOTE/AOTV |
| Mangrove | M2AT | 20 | 15+ trees; each point is the best etherwarp spot on its tree |

They were shared publicly on Waypointer's route library (waypointermod.com) by the people named. Loading one again later keeps your best lap.

### Coin log (`/sz coins`)

Every time your purse changes, Skyzen checks what just happened in chat and writes it down with the reason. It knows bazaar buys and sells, buy orders, auction purchases, sales and fees, slayer quests, NPC buys and sells, the bank, Archfiend Dice and more. Small changes with nothing to explain them become "Mob coins", and anything else is "Other". `/sz coins` shows money in and out by reason this session, plus the latest changes. The coin box (off by default, `/sz` → Items) shows the last few as they happen.

### Trade chat price check

When someone in chat is selling or buying an item and gives a price ("selling hyperion 900m", "lf juju 7m", "s> terminator 1.2b"), Skyzen adds a line under it: "↳ Hyperion: lowest BIN 950M · asking 900M (5% under)". It's green when they're asking well under, red when well over. It only looks at items worth at least 1M (you can change that) and at most one line every 1.5 seconds.

### Goals (`/sz goal`)

`/sz goal coins 100m`, `/sz goal bosses 50`, `/sz goal xp farming 5m` or `/sz goal zealots 1000`. The goal box shows a progress bar, your rate and when you'll get there at that rate, counting from when you set it. Reaching it shows a title and plays your alert sound. `/sz goal clear` removes it.

### Accessory colours and `/sz mp`

- **Missing enrichment**: an accessory of Legendary rarity or above with no enrichment gets its whole slot coloured (purple by default). It works in every menu, so you see it in your bag, your inventory and the auction house.
- **Missing recombobulator**: an accessory that would gain magical power from a recombobulator gets a gold bar along the top of its slot. Mythic accessories are left out, as a recombobulator doesn't add power to them.
- **`/sz mp`**: flip through every page of your Accessory Bag, then type `/sz mp`. It counts your accessories by rarity, adds up the magical power (before family upgrades and the Hegemony or Abicase extras), lists the ones without an enrichment with the cheapest enrichment's price, and groups the ones without a recombobulator by how much power each would add (+6 for Legendary, +4 for Epic and Rare...) with coins per magical power.

Both colours can be changed or turned off in `/sz` → Items.

### Upgrades left

Hover a weapon, armour piece, equipment or accessory and Skyzen lists what's missing: a **Recombobulator**, **Hot Potato Books** (out of 10), **Fuming Potato Books** (out of 5), **The Art of War** on weapons, **The Art of Peace** on armour, an **Enrichment** on accessories. Each comes with today's price, and "All of it" at the bottom is what finishing the item costs. A finished item says so.

### Kuudra (`/sz kuudra`)

**Supply tentacles.** While you're getting supplies, a tentacle can pull you off the supply you're picking up. It only does that if you're moving or facing it, and only within about 20 blocks of where it came up out of the lava. From the start of a run until Elle has all her supplies, Skyzen tracks every tentacle and shows you:

- **where each one can grab you**: the edge of its reach drawn on the ground near you (red if you're inside it, orange if not), and a red marker on its tip;
- **which supplies are safe**: a green box and beam on supplies no tentacle can reach, red on the ones it can. The Kuudra box counts them ("2 clear · 3 in reach") and points to the nearest clear one;
- **the safe spots** (shop and square) with green sparkles, and the way to the nearest one when a tentacle can reach you;
- **while you pick a supply up** with a tentacle in reach: **LOOK AWAY** (with where the tentacle is) if you're facing it, **STAND STILL** if you're moving, and a green "it can't pull you" on your action bar once you're still with your back to it. Your alert sound plays when a warning starts.

**Slam zones.** Before a Kuudra tentacle slams down, Hypixel paints the floor it will hit in coloured terracotta (green, lime, yellow, orange, pink or red). Inside Kuudra's Hollow, Skyzen looks at the floor 12 blocks around you a few times a second:

- every slam zone is filled in and outlined in its own colour, so you can see where it ends even in the middle of a fight;
- when you're standing in one (or about to land in one) you get a big **MOVE!** with an arrow and distance to the nearest safe floor, and your alert sound;
- that safe spot gets green sparkles. Safe means solid floor with no slam floor within a block of it, because the edge of a slam still catches you;
- the Kuudra box says "Floor clear", how far the nearest zone is, or which way to go.

**Splits.** From Elle's "I will go and fish up Kuudra!" it times **Supplies**, **Build**, **Stun** (or **Fuel** on Basic), **DPS**, and then **Kill**, or **Skip** and **Lair** on Infernal, with supplies picked up (4/6) on the way. Each phase is green or red against your best for that tier, and a chat line at the end gives every phase and whether it's a new PB. `/sz kuudra` lists your bests.

### Bazaar order watcher (`/sz orders`)

When you set up a buy order or sell offer, Skyzen remembers it. Opening **Manage Orders** in `/bz` syncs the list with what you really have. While you have orders it checks the bazaar every minute and tells you (title, alert sound, alert page) when someone **outbids** your buy order or **undercuts** your sell offer, with their price and the gap. You hear about each new price once. Filled, cancelled and claimed orders drop off by themselves. The Bazaar orders box shows each order and whether it's still on top. Hypixel's bazaar numbers can be a minute old, so treat it as a nudge to check.

### NPC pays more, shop value, drop guard, inventory

- **NPC pays more**: items an NPC pays clearly more for than you'd get on the bazaar (instant sell, after tax) or the auction house get a green bar under them, and the tooltip says how much more, for the whole stack.
- **Shop value**: in shops that cost Bits, Copper, Motes, Pelts or North Stars, every item's tooltip says how many coins you'd get per point if you sold it, and the three best buys in the shop get a gold, silver or bronze corner. Items that also cost coins are left out.
- **Drop guard**: pressing Q on something worth 1M or more (you can change that) in your hand or inventory does nothing the first time and says what it's worth. Press Q again within 3 seconds to really drop it.
- **Inventory full**: a title and your alert sound when your inventory fills up (new drops go to your stash). The Inventory box shows free slots when you're down to 2, and how much is in your stash until you pick it up.

All of these are in `/sz` → Items.

### Mob highlighter (`/sz highlight`)

Mobs you care about get Minecraft's glowing outline, seen through walls, each group in its own colour (change them in `/sz` → Mobs):

| Group | What | Colour |
| --- | --- | --- |
| Your slayer boss | The boss you spawned | Aqua |
| Slayer mini-bosses | Revenant Champion, Sven Alpha, Voidcrazed Maniac, Burningsoul Demon and the rest (and anything under a "SLAYER MINIBOSS" tag) | Gold |
| Rare sea creatures | Legendary and Mythic ones: Lord Jawbus, Thunder, the Loch Emperor and so on | Purple |
| Diana rare mobs | Minos Inquisitor, Minos Champion, King Minos, Sphinx, Manticore | Green |
| Your own list | `/sz highlight add <name>` (any part of the name). `remove <name>`, `clear` | White |

It only outlines mobs with a health tag (not holograms), skips invisible ones, and looks 48 blocks around you.

### Item prices (`/sz price`, `/sz value`, **V**)

- **On tooltips**: bazaar buy and sell price, or the lowest BIN for auction items, and what your whole stack is worth. NPC price is there too if you turn it on. Turn each part on or off in `/sz` → Items.
- **V in a menu**: open a chest, backpack, Ender Chest page or storage and press **V**. Skyzen says what everything in it is worth and lists the top items. Your own inventory rows aren't counted. Change the key in Options > Controls > Key Binds > Skyzen.
- **`/sz price <item>`**: bazaar buy, sell offer and instant sell (and a sack-full), lowest BIN and NPC price. Part of the name is enough: `/sz price hype`, `/sz price e diamond`.
- **`/sz value`**: what your inventory (and armor) is worth, with the top items.

### Chat cleaner (`/sz chat`)

Hides spam you never read. Each kind is on or off in `/sz` → Chat. It runs after every mod's normal chat listeners, so hiding a line never stops Skyzen or another mod from reading it.

On by default: other mods' `{"server":...}` lines, blocks in the way, ability cooldowns, ability damage (Implosion, Spirit Sceptre...), kill combo, immune to damage, healing messages, Watchdog notices, bazaar and auction "processing" lines, daily buff messages, GEXP and event XP, teleport pads.
Off by default: warping and loading, profile messages, Autopet, stash reminders, guild and friend joins, show-off messages, "slow down" warnings.

`/sz chat` shows how many lines of each kind were hidden this session.

### Alerts

A title, your alert sound and the second-screen page for: **bazaar order filled**, **auction sold**, **outbid**, and **server restarting** (the sidebar's "Server closing" countdown, at the start and again at 1 minute, 30 seconds and 10 seconds, so you can warp out in time). The **low health warning** (off by default) pulses a red glow round the screen with a low sound when your health drops below the level you pick. Test it in `/sz` → Alerts.

### Waypoints (`/sz wp`)

- Coordinates in party, guild or co-op chat become a waypoint: `x: 12, y: 70, z: -40` (what most mods send) or three plain numbers. Turn off **Only party, guild, co-op** to also take `x: y: z:` from all chat. Any words with the coordinates become its name.
- Each one gets a box, a beam of light and its distance, through walls, and a line in the Waypoints box with an arrow, distance, height and age. They disappear when you get there and after 3 minutes (you can change both). Changing server or island clears them.
- `/sz wp add [name]` marks where you're standing, `/sz wp share [note]` sends your coordinates to party chat (or bind **Share my position with party** in Key Binds), `/sz wp remove <n>`, `/sz wp clear`.

### Dungeon splits (`/sz dungeon`)

Times your run from Mort's first line: **Blood open**, **Blood clear**, **Boss**, then on Floor 7 and Master 7 **Maxor**, **Storm**, **Terminals**, **Goldor**, **Necron**, and **Done**. The splits box shows each split in green when you're ahead of your PB and red when behind, with the difference. At the end a chat line gives your total, blood and boss times and whether it's a new PB. `/sz dungeon` lists your bests on every floor.

### Pet box, calculator and session

- **Pet box** (`/sz` → Skills): your current pet and level, from Autopet and summon messages, with XP when the tab list's Pet widget is on (`/widget`).
- **`/sz calc 64*1.2m + 500k`**: + - * / ^ ( ) and %, with k, m and b. `x` works for times.
- **`/sz session`**: how long you've played, profit, slayer bosses, Zealots, dungeon runs, what you're training and how much spam was hidden.

### Best chest finder (`/sz chests`)

Points out the most valuable chest on your island.

- Minecraft only sends a chest's items when you open it, so **open your chests once** and Skyzen remembers what's in each one (chests and trapped chests, large chests counted once). Open one again to update it.
- Values use current prices (bazaar sell offer or instant sell, or lowest BIN), so they stay up to date as prices move. Items with no price count as 0.
- On your island, the most valuable chest gets a **beam of light** rising from it and gold **sparkles** round its edges, and the **Best chest** box shows its value, the best item in it and an arrow pointing to it with the distance (and how far up or down).
- Only your own island counts (not when visiting someone), and each profile has its own list. Breaking a chest or emptying it takes it off the list.
- `/sz chests` lists your top 10 with coordinates. `/sz chests clear` forgets this profile's chests. Settings are in `/sz` → Chests; move the box with `/sz hud`.

### Dragon loot wheel (`/sz wheel`)

When a dragon you helped kill goes down (you placed an eye or did damage), a roulette wheel spins on screen and stops on your drop.

- It finds your drop from the items Hypixel drops for you after the kill: their SkyBlock ID says what they are, and the name tag floating right over an item names it when it has no ID. A name tag on its own (another player's Ender Dragon pet walking past, an NPC) never counts. It also watches what you pick up.
- **Every drop has its own slot:** the four armour pieces, the Aspect of the Dragons, the Ender Dragon pet, Dragon Claw, Dragon Horn, Dragon Scale, Pearlescent Dye, the Travel Scroll to Dragon's Nest, and fragments in between. A drop that isn't any of those lands on one of the rare drops' slots, and that slot shows the real item and its name.
- Loot takes 10 to 30 seconds to turn up. Until it does, the wheel waits small and slow in the bottom right corner. It lands on Fragments when only fragments have turned up; if your real drop comes later it glides round to it ("ACTUALLY..."). If nothing turns up within about a minute it goes away.
- **Icons look like they do in game.** The helmet is the dragon's own head, the chestplate, leggings and boots are the leather in that dragon's colours, the pet is the Ender Dragon pet head, and with Hypixel's resource pack loaded (it is on the server) the Aspect of the Dragons and the fragments use Hypixel's own models. The claw, horn and scale use Hypixel's reforge stone models (a bone, goat horn and phantom membrane if Hypixel's pack isn't loaded), the dye is its head and the scroll is a map. The slot it lands on and the result card show the actual item Hypixel dropped for you when it's seen. Texture packs that retexture SkyBlock items by ID (FurfSky and the like) still apply.
- The wheel is just for show: Hypixel has already decided your drop when the dragon dies.
- Settings in `/sz` → Gambling: **Dragon loot wheel** on/off, **Wheel ticking**, **Wheel position** (middle, top, left, right), **Wheel size**, and **Spin** for a test. `/sz wheel` (or `/sz wheel superior`) spins a test wheel too.

### Skill tracker (`/sz skills`)

Works for all 12 skills: Farming, Mining, Combat, Foraging, Fishing, Enchanting, Alchemy, Taming, Carpentry, Hunting, Runecrafting and Social.

- Every time you gain skill XP, Hypixel shows it above your hotbar, like "+6.3 Foraging (24/750)". Skyzen counts it from there, so it doesn't matter how you got the XP.
- For your levels, turn on **Skills** in `/widget`. Skyzen reads " Farming 54: 61.2%" from your tab list. Without it, Skyzen works the level out from the XP needed when it can.
- The skill box shows the skill you're training: level, a progress bar, XP per hour, XP this session, and how long until the next level at your current rate. **Show → Every skill** lists each skill you've trained this session instead.
- **XP/h only counts time you're actually gaining XP.** After the pause time (2 minutes by default) with no XP, the box says "paused" and the clock stops, so breaks don't drag your rate down.
- When a skill levels up you get a big title, the Level up sound and an alert on the second-screen page.
- If Hypixel shows your skill XP as a percentage ("+1.1 Mining (48.39%)") instead of numbers, Skyzen still works, but very small gains that don't change the percentage can be missed.
- `/sz skills` shows every skill this session in chat. `/sz skills reset` starts again. Numbers are for this session and reset when you restart the game.

### Profit tracker (`/sz profit`)

Shows how many coins you're making for each skill, and overall.

- **What counts:** items that land in your inventory or go into your sacks, valued at the bazaar (sell offer by default, or instant sell) or the lowest BIN, plus small coin drops from kills (up to 50k, right after you gain skill XP).
- **Which skill gets it:** the one you gained XP in during the last minute. Anything you pick up when you haven't been training (a drop from a party, a trade) goes under "Other".
- **No double counting:** when your compactor turns 160 melons into an Enchanted Melon, the 160 melons come off again. Items you put into your sacks from a menu aren't counted a second time when the "[Sacks]" message reports them, items you take out with `/gfs` aren't counted at all, and items you already had (potions, tools, your own sugar) never count when you use them up.
- **Not counted:** taking items out of a chest, your sacks (menu or `/gfs`) or the bazaar, selling (that turns items into coins, so it isn't new profit), and big purse changes.
- The skill box shows the coins made for that skill and coins per hour. The overall **Profit** box (turn it on in `/sz` → Skills, move it with `/sz hud`) shows the total, each skill and your top items.
- Coins per hour only count time you're earning, like XP/h.
- `/sz profit` lists everything in chat. `/sz profit reset` starts again. Numbers are for this session and reset when you restart the game.

### Timers and alarms (`/sz timer`, `/sz alarm`)

| Command | What it does |
| --- | --- |
| `/sz timer 10m Cake` | A 10-minute timer called Cake. Use `90s`, `1h30m`, `1.5h`, `2d`, `5:00` (minutes:seconds), `1:30:00` or just `45` (minutes) |
| `/sz timer repeat 20m Bits` | Goes off every 20 minutes until you remove it |
| `/sz alarm 18:30 Jacob` | Goes off at 18:30 (today, or tomorrow if that's passed). `6pm`, `6:30pm` and `6:30 pm` work too |
| `/sz alarm daily 18:55 Dark Auction` | Goes off at that time every day |
| `/sz timers` | Lists your timers with numbers |
| `/sz timer remove 2` / `remove Cake` / `clear` | Removes one, or all of them |

- They show in the Timers box, counting down, and turn gold in the last minute. Alarms more than an hour away show the time they'll go off. ↻ marks ones that repeat.
- When one goes off: its name big on screen, a sound (Bell by default, change it or turn it off in `/sz` → Timers), a chat line, and the second-screen alert page with a Windows notification.
- They're saved in `config/skyzen.json`, so they keep going if you restart the game. Any that went off while the game was closed are listed in chat when you get back.
- `/sz` → Timers also has a quick timer (pick 5 minutes to 2 hours and press Start) and Remove buttons for your next 5.
- Alarms use your PC's clock and time zone.

## Commands

| Command | What it does |
| --- | --- |
| `/sz` | Opens the settings window |
| `/sz flips` | Lists the top auction flips. Click **[OPEN]** |
| `/sz last` or **O** | Opens the newest flip alert, then the next one |
| `/sz open <number>` | Opens flip number N from the list |
| `/sz app` | Opens the Skyzen web page in your browser |
| `/sz hud` | Move, resize, hide or tidy the HUD boxes, one situation at a time |
| `/sz fishing` | Plays your bite sound |
| `/sz alerts` | Opens the second-screen fishing alert page |
| `/sz rare` | Sends a test rare catch alert |
| `/sz zealot` | Zealot kills, eyes, pity and drops. `reset` restarts the session, `clear confirm` wipes it |
| `/sz gamble` | Dragons, dice and Divan runs: spent, done, made. `clear confirm` resets it |
| `/sz skills` | XP, XP/h, progress and time to next level for each skill this session. `reset` starts again |
| `/sz profit` | Coins made per skill and overall this session, with top items. `reset` starts again |
| `/sz sven` | Sven T5 possessed wolf glow: what it's looking for and what's possessed now |
| `/sz glow` | Makes the nearest mob glow for 10 seconds (checks the glow works) |
| `/sz record` | Saves what's around you to a file for 3 minutes. Add seconds (`/sz record 60`) or `stop` |
| `/sz chests` | The most valuable chests on your island with coordinates. `clear` forgets them |
| `/sz slayer` | Slayer bosses, kill times, PBs, XP/h, RNG meter. `reset` restarts the session, `pbs clear` forgets your bests |
| `/sz highlight` | Mob highlighter groups. `add <name>`, `remove <name>`, `clear` for your own list |
| `/sz price <item>` | Bazaar, lowest BIN and NPC price for anything |
| `/sz value` | What your inventory is worth. Press **V** in a chest or backpack for that menu |
| `/sz chat` | What the chat cleaner hid this session |
| `/sz wp` | Waypoints. `add [name]`, `share [note]`, `remove <n>`, `clear` |
| `/sz dungeon` | Your dungeon split PBs on every floor |
| `/sz calc <sum>` | Calculator with k, m and b |
| `/sz session` | Everything from this session in one place |
| `/sz rng` | RNG meter odds: chance per boss, bosses until guaranteed, chance it drops first, dry streaks. Add a boss (`/sz rng sven`), or `mf <n>` |
| `/sz luck` | Your slayer luck: drops had against drops expected |
| `/sz route` | Etherwarp routes: `record <name>`, `add`, `undo`, `stop`, `import <name>`, `export [name]`, `load <name>`, `off`, `skip`, `back`, `restart`, `delete <name>` |
| `/sz coins` | Where your coins came from and went this session |
| `/sz mp` | Your accessory bag: magical power, missing enrichments, best recombobulators |
| `/sz diana` | Burrows, rare mobs, luck and coins. `import` fills in past events from your logs, `card` scratches a test card, `reset confirm` clears it |
| `/sz check` | What Skyzen can read from the game right now |
| `/sz kuudra` | Kuudra phase bests for every tier and the floor under you |
| `/sz orders` | Your bazaar orders and whether they're still on top. `clear` forgets them |
| `/sz goal <kind> <amount>` | A goal (`coins 100m`, `bosses 50`, `xp farming 5m`, `zealots 1000`) with progress and ETA. `clear` removes it |
| `/sz nucleus` | A test nucleus scratch card |
| `/sz slots` | Test spin of the Divan slot machine |
| `/sz card` | Deals a test drop card |
| `/sz deaths` | This session's deaths and your nemesis. `test` shows a sample recap |
| `/sz binder` or `/sz trophies` | Your trophy cards and best pulls |
| `/sz binder raids` | Opens it at a set (or `pulls`) |
| `/sz packs` | Open your card packs, and see today's jobs |
| `/sz packs test` | A pack that isn't kept |
| `/sz trophies list` | Every trophy in chat, unlocked or not |
| `/sz dragons` | Your last dragon fights and every drop's count |
| `/sz note <player> [text \| clear]` | A note on a player, shown when they join your party or group. `/sz notes` lists them |
| `/sz bedtime <30m \| 1h \| 01:30 \| off>` | Bedtime reminder, then Session Wrapped |
| `/sz p3` | Your class and your terminal jobs in each Goldor section, plus your terminal bests. `test` shows a sample report card and PY timer |
| `/sz wrapped` | Session Wrapped slides. Again to close |
| `/sz wheel` | Test spin of the dragon loot wheel. Add a dragon (`/sz wheel superior`) to pick which |
| `/sz route presets` | The built-in Galatea foraging routes. `/sz route preset <name>` turns one on |
| `/sz sinkers` | Icy Sinkers and Frozen Steves. `pc` sends it to party chat, `set <n>` sets the total, `reset` clears the Steve count |
| `/sz timer <time> [name]` / `/sz alarm <time> [name]` | Timers and alarms, see above. `/sz timers` lists them |
| `/sz stonks` | Your current round, recent rounds and total profit |
| `/sz stonks test` | Sends a test round-ending warning |
| `/sz stonks got <n>` / `bid <coins>` / `price offer`/`insta` / `clear confirm` | Fix or manage your Stonks history |
| `/sz mute` / `/sz unmute` / `/sz status` | Flip alerts on/off, link status |

`/ff` still works as before. Typed on its own, it lists flips.

## Safety

- The web link listens on `127.0.0.1:47827` only, so other computers can't reach it.
- It only ever runs `/viewauction <id>` or `/bz <item>`. Anything else the page sends is refused.
- The Stonks tracker reads the Stock of Stonks price from Hypixel's public API every few minutes while it's in use. With the round-ending warning on, it also checks the mayor every 30 minutes.
- The trackers only read: your tab list, sidebar, chat, inventory and the name tags around you. For prices (tooltips, trackers, menu values) Skyzen downloads Hypixel's bazaar and item list and the lowest-BIN price list Skyblocker uses (hysky.de) every few minutes. With **Update notes** on it asks GitHub for Skyzen's newest version every 6 hours. Turn off **Prices on items** in `/sz` → Items and it only downloads while a tracker needs prices. Nothing about you is sent to either.
- `/sz diana import` reads the log files in this profile's own `logs` folder, only when you ask, and keeps nothing but the totals.
- Muting a sound and playing your own are client-side only.
- The only things Skyzen ever types for you are party chat lines you asked for (sinker count, `/sz wp share`, and the slayer kill time if you turn that on). The chat cleaner only hides lines on your screen.
- The slot colours, slam zone outlines and drop guard only change what's drawn on your screen or stop your own key press; nothing extra is sent to the server.
- Route markers are entities that only exist on your screen. They can't be clicked or hit, and nothing about them is sent to the server.

## Troubleshooting

- **Build says it needs Java 25**: install Temurin 25 and open a new command window. If you have older Java too, type `set JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-25...` (your folder name) before building.
- **A feature does nothing**: type `/sz check` on SkyBlock. It lists what Skyzen can read; a red cross is the reason. Check the version in it is the one you just installed.
- **Game crashes on start**: Fabric API is missing or for another Minecraft version, or it's the Skyzen jar for another Minecraft version (the 26.3 one ends in `-mc26.3`).
- **The page says Game not connected**: newer Chrome and Edge ask to "access other apps and services on this device". Allow it, or use `/sz app`.
- **Zealot box says "Turn on Bestiary or Pity in /widget"**: Hypixel only puts those numbers in the tab list if the widget is on. Type `/widget` and turn on Bestiary and Pity.
- **Dice rolls aren't counted**: Skyzen spots rolls from your purse on the sidebar. Make sure the sidebar shows your Purse.
- **Skill box shows no level**: turn on Skills in `/widget`.
- **Skill box never shows up**: it only appears for 5 minutes after you gain skill XP. Turn off "Only while training" in `/sz` → Skills to keep it on screen.
- **Profit seems low**: items with no bazaar or BIN price count as 0. A sell offer can be much higher than instant sell, so check which one **Value items at** is set to.
- **Profit box never shows up**: turn on **Overall profit box** in `/sz` → Skills. It hides 5 minutes after you last earned anything unless you turn off "Only while earning".
- **No sound on a bite**: check Custom bite sound is on, then use **Test sound**. Your Master volume in Minecraft's sound settings also applies.

## Credits

Built from the official Fabric example mod (CC0). Fish-bite detection follows the same "!!!" marker that Skyblocker uses, Bestiary, Pity and Skills tab lines and the skill XP action bar follow the formats SkyHanni reads, skill XP tables come from the NEU repo, and the sea creature spawn messages and rarities come from Skyblocker's list (github.com/SkyblockerMod/Skyblocker). Chat filter patterns, slayer, dungeon split and pet message texts follow Skyblocker's and SkyHanni's. RNG meter XP requirements come from the NEU repo (constants/rngscore.json), the RNG meter menu format from NEU, the 3× meter boost from the Hypixel wiki, route import formats from Skyblocker, the dragon item skins and colours from the NotEnoughUpdates item repo, the built-in foraging routes from M2AT, scripttkittyy and Kassumi_ (via waypointermod.com), the Kuudra slam floor colours, supply positions, safe spots and Elle's lines from Skyblocker's Kuudra helpers, the "moving or facing" rule from the Hypixel wiki, the tentacle's build and 20-block reach from Phantom Addons' measurements, the pile positions and build signs from Odin (BSD 3-Clause) and LinusAddons (MIT), and reading Kuudra's health in the lair from IQ (Apache-2.0). Nucleus loot odds come from the drop table on the Hypixel SkyBlock Wiki. Diana mob spawn weights are from Hypixel's October 2025 patch notes. Goldor terminal and lever positions and the class plan are the M7 Guides community's (via Stella's terms.json); the Storm and Goldor timings (PY 55 ticks, pad 20, lightning 520, Goldor 60, terminals 64) and counting server ticks from ping packets follow Odin (BSD 3-Clause). Data comes from Hypixel's public API, NotEnoughUpdates and SkyShards (MIT). MIT licence, see `LICENSE`.
