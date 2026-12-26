# CFtag

An Android app for reading and writing Creality RFID filament spool tags. Works alongside [CFsync](https://github.com/koen01/Filament-Management) and [Spoolman](https://github.com/Donkie/Spoolman) to give you a seamless, end-to-end filament tracking workflow.

This is a redesign of [koen01/cftag](https://github.com/koen01/cftag) with a new interface. It installs next to the original app.

> Based on the excellent [K2-RFID](https://github.com/DnG-Crafts/K2-RFID) by DnG-Crafts — big thanks for their hard work and open-source contribution.

---

## What it does

Creality K1/K2/Hi/CFS printers use MIFARE Classic 1K NFC tags on filament spools to identify filament type, colour, and vendor. CFtag lets you read and write those tags from your Android phone — so you can tag your own spools, re-tag spools with different filament, or link a physical tag directly to a Spoolman spool entry.

When used together with **CFsync** and **Spoolman**, the full loop looks like this:

```
CFtag (phone)  ──write──▶  RFID tag on spool
                              │
                              └──▶  Creality printer reads tag, knows filament
CFtag          ──REST──▶   Spoolman  ◀──sync──  CFsync
                              │
                              └──▶  Usage tracking, remaining weight, history
```

1. **CFtag** writes filament data + a Spoolman spool ID onto the RFID tag.
2. The printer reads the tag and selects the correct filament profile automatically.
3. **CFsync** syncs filament data between your printer and Spoolman.
4. **Spoolman** tracks remaining weight and usage history across all your spools.

---

## Screenshots

<p align="center">
  <img src="docs/main.png" width="22%" alt="Main screen" />
  <img src="docs/filaments.png" width="22%" alt="Choosing a filament" />
  <img src="docs/colour.png" width="22%" alt="Choosing a colour" />
  <img src="docs/write.png" width="22%" alt="Writing the second tag" />
</p>

---

## Key features

### Both tags in one go
Creality's spools carry two tags with the same data. Press **Write tags**, hold the first tag to the phone, then the second. Each tag is read back after writing to check it. If a tag is locked, of the wrong kind, or moved too early, the app says which it is.

### Written before
The main screen lists the filaments you wrote last. Tap one to use it again.

### Spoolman integration
- Create a spool in Spoolman from the filament you chose, then write its tags.
- Or pick a spool that is already in Spoolman from a searchable list.
- The Spoolman spool ID is stored in the tag's serial number field, creating a stable cross-system identifier between the physical tag, the printer, and Spoolman.

### Read existing tags
Press **Read tag**, or just hold a tag to the phone while the app is open.

### Filament database
The app downloads the filament list for your printer from Creality. You can also get it from your own printer over the local network (this needs root access).

---

## Requirements

- Android phone with NFC
- MIFARE Classic 1K NFC tags (the standard Creality spool tag format)
- Creality K1 / K2 / Hi / CFS series printer
- (Optional) [Spoolman](https://github.com/Donkie/Spoolman) instance on your local network
- (Optional) [CFsync](https://github.com/koen01/Filament-Management) for printer ↔ Spoolman sync

---

## Use

1. Install the APK and choose your printer. The app downloads the filament list, so you need internet for this step.
2. Choose the filament, colour and spool size. If your brand isn't listed, use the Generic entry for the same material.
3. Press **Write tags** and hold the tags to the back of the phone, one after the other.
4. Stick one tag on each side of the spool.

You can write a tag again when you put other filament on the spool.

For Spoolman, turn on **Use Spoolman** in the settings and fill in the address and port (default `7912`).

> Some phones can't read MIFARE Classic tags. The app tells you when it finds one it can't open.

---

## Build

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest                    # writes and reads simulated tags, opens every screen
./gradlew testDebugUnitTest -Pshots=/tmp/shots # the same, and saves pictures of the screens
```

---

## ESP32 Hardware Option

Don't have an Android phone with MIFARE Classic support? There's an ESP32-based alternative.

The `Arduino/ESP32/` folder contains firmware for the [K2-RFID ESP32 hardware](https://github.com/DnG-Crafts/K2-RFID/tree/main/Arduino/ESP32) — a drop-in replacement that serves a web interface mirroring the app's functionality.

**Same hardware, same wiring** (RC522 RFID reader, SS=GPIO5, RST=GPIO21, speaker=GPIO27). Flash the firmware, connect to the `K2_RFID` WiFi AP, open `http://10.1.0.1`.

Features:
- Read and write Creality RFID tags
- Spoolman integration — pick an existing spool or create a new one, write the tag, auto-PATCH the spool with the tag UID
- Two-tag write workflow
- OTA firmware updates
- Runs fully local, no phone needed

See [`Arduino/ESP32/README.md`](Arduino/ESP32/README.md) for build and setup instructions.

---

## Credits

The original [CFtag](https://github.com/koen01/cftag) is by koen01. It is a fork of [K2-RFID](https://github.com/DnG-Crafts/K2-RFID) by DnG-Crafts. The core tag format, encryption, and filament database handling are their work.
