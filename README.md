# FlowMessage – saját SMS-alkalmazás Androidra

Samsung One UI-stílusú üzenetküldő, a [FlowPhone](https://github.com/szsolt76/zs-phone) testvérappja.
Kotlin + Jetpack Compose, minimum Android 10 (API 29).

## Funkciók
- Beszélgetéslista keresővel, szűrővel, elhúzással, olvasatlan jelvényekkel
- Buborékos beszélgetésnézet, küldési/kézbesítési állapot, újraküldés, másolás, továbbítás
- Új üzenet névjegyből vagy számmal
- SMS és **MMS** fogadás/küldés (képek automatikus letöltése, csatolás, tömörítés), értesítés válasz- és olvasott-gombbal
- Kijelölés hosszú nyomásra (másolás, szövegrész kijelölése, továbbítás, megosztás, törlés), szerkesztő gombok az írómezőnél
- Beállítások: téma, színséma, vékony One UI betűk, 120 Hz, buborékméret, Enter = küldés, kézbesítési jelentés

## Telepítés
GitHub → **Releases** → legfrissebb `flowmessage-vX.Y.Z.apk`. Első indításkor fogadd el alapértelmezett SMS-appnak.
Minden kiadás ugyanazzal a kulccsal van aláírva (`app/zsmessage.jks`), így a frissítések egymásra telepíthetők.

## Release készítése
Emeld a `versionName`-et az `app/build.gradle.kts`-ben, frissítsd a `RELEASE_NOTES.md`-t, és a commit üzenetébe írd: `[release]`.

## Felépítés
```
app/src/main/java/hu/zsmessage/
├── MainActivity.kt              # lista + animált rétegek (beszélgetés, új üzenet, beállítások)
├── sms/
│   ├── SmsRepository.kt         # beszélgetések, üzenetek, olvasott, törlés, bejövő mentése
│   ├── SmsSender.kt             # küldés + küldési/kézbesítési visszajelzés
│   ├── Receivers.kt             # SMS_DELIVER, WAP push, értesítés-műveletek, „válasz üzenettel”
│   └── MessageNotifications.kt  # MessagingStyle értesítés, válasz, olvasott
├── mms/
│   ├── MmsPdu.kt                # MMS PDU kódoló/dekódoló (WSP)
│   └── MmsTransport.kt          # MMS letöltés, küldés, tárolás
├── data/                        # beállítások, névjegyek
└── ui/                          # téma, komponensek, képernyők
```

## Tervek
- [ ] Csoportos üzenetek küldése
- [ ] Rögzített (kitűzött) beszélgetések, archiválás
- [ ] Ütemezett üzenet
