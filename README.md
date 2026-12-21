An unofficial, personally maintained continuation of **[Umapyoi](https://github.com/0999312/umapyoi)**, the
*Uma Musume Pretty Derby*-themed "Training & Inheritance" mod for Minecraft. 

[![CurseForge Downloads](https://img.shields.io/curseforge/dt/1855028?logo=curseforge&label=CurseForge&color=F16436)](https://www.curseforge.com/minecraft/mc-mods/umapyoi-newgen)
[![Modrinth Downloads](https://img.shields.io/modrinth/dt/umapyoi-newgen?logo=modrinth&label=Modrinth&color=00AF5C)](https://modrinth.com/mod/umapyoi-newgen)

publish! But its far from an launch. Im so CRY


> [!IMPORTANT]
> This is **not** an official Umapyoi release; it is a personal update.
> 
> The model in this fork was created by me. Please do not report bugs found in this fork to the original authors.
> 
> For any models not explicitly credited otherwise, the source is the original development team, and all rights belong to them. I realize my previous statement may have been ambiguous, so I am providing this clarification.
>
> Clarification: Many of the more complex features were written and implemented by AI. I was not heavily involved in that part of the coding (only code i mean). However, I did create the model myself.
> 
> **Most of the code consists of complex mathematical formulas, coordinate transformations, and mathematical model design, tasks that would take humans days or even weeks to complete on their own, just through trial and error.
I personally reviewed every change, including code health, so I personally didnt see any issues. I DO NOT wish to get caught up in any frustrating social or promotional disputes, so I am making this final statement here.
I take full responsibility for everything I do or made and will not use any content that has not been verified and adjusted. I simply want to create the work I envision. I am just an ordinary person. if you are care about these matters, please leave me alone.**



## About this fork???

- Official updates are merged in whenever there are any. (maybe!? Because some of the changes conflict with my current structure. im really sry for that!!!)
- fixes, balance tweaks, and support for newer Minecraft versions.
- **Planned:** many qol updates and more Umamusume models.

## Supported versions :D

Older versions are no longer maintained. Only the **1.21** line is maintained, plus possible future
**26.1+** updates.

| Branch                                          | Minecraft | Loader          | Mod version    | Status                 |
| :---------------------------------------------- | :-------- | :-------------- | :------------- | :--------------------- |
| [`Alpha-1.21`](../../tree/Alpha-1.21)           | 1.21.1    | NeoForge 21.1.x | 2.2.0-1.21.1 (NewGen 0.2.0 alpha) | 🧪 Newest, changes often |
| [`Beta-1.21`](../../tree/Beta-1.21)             | 1.21.1    | NeoForge 21.1.x | 2.2.0-1.21.1 (NewGen 0.2.0 beta)  | 🔧 Tested in Alpha first |
| [`1.21`](../../tree/1.21)                       | 1.21.1    | NeoForge 21.1.x | 2.1.4-1.21.1 (NewGen 0.1.4)       | ✅ Stable                |
| *(future)*                                      | 26.1+     | —               | —              | 🗓️ Planned              |
| [`1.20.1-outdated`](../../tree/1.20.1-outdated) | 1.20.1    | Forge 47.x      | 1.12.72-1.20.1 | ❌ No longer maintained |
| [`1.18.2-outdated`](../../tree/1.18.2-outdated) | 1.18.2    | Forge 40.x      | 1.5.28-1.18.2  | ❌ No longer maintained |

If youre interested in the latest updates
please check out the Alpha branch (newest, may break) or the Beta branch :P
New things land in Alpha first, then move to Beta once they hold up.
The 1.21 branch will only be updated when a major update is fully completed
(Or perhaps for critical bug fixes? Anyway, I just threw this together randomly, so dont expect me to be punctual)

## Requirements (1.21 branch)

| Mod                     | Version                |                                                              |
| :---------------------- | :--------------------- | :----------------------------------------------------------- |
| Minecraft               | 1.21.1                 | required                                                     |
| NeoForge                | 21.1.0 or newer        | required                                                     |
| Mysterious Mountain Lib | 1.3.16-1.21.1 or newer | required                                                     |
| Curios API              | 9.0.5+1.21 or newer    | required                                                     |
| Patchouli               | 1.21-87-NEOFORGE       | recommended, for the in-game guidebook *Tracen Trainers' Manual* |
| JEI                     | 19.x                   | optional, for recipe viewing                                 |

## Changes? (NOWAY I DIDNT DO ANYTHING)

- Synced the official **1.4.11** and **1.4.12** changes onto 1.21.1.
- Build fix for **Curios 9.2.0**
- New Umamusume models in coming
- race :D

## Gameplay at a glance

- i should rewrite someday
- oh u can just check my issues :3

## Roadmap

- [ ] More Umamusume models??
- [ ] Port to Minecraft 26.1+ 
- [ ] endless QoL T-T
- [ ] bro actually i dont know yet

## Credits

- **Original mod:** [Umapyoi](https://github.com/0999312/umapyoi) by the *Tracen Academy Minecraft Group*,
  led by Zheng Syameimaru. All original code, models and textures belong to them and their contributors
  (see the credits page in the in-game manual). Thanks to them for this base!
- **This fork:** new models and changes by [KaguyaFX](https://github.com/KaguyaFX).
- **Racecourse maps:** the layouts of Fukushima, Kokura, Chukyo, Kyoto, Nakayama, Hanshin, Niigata,
  Kawasaki, Morioka, Funabashi and Oi are traced from [OpenStreetMap](https://www.openstreetmap.org/copyright)
  data, © OpenStreetMap contributors. Tokyo, Sapporo and Hakodate are based on the public-domain (CC0)
  course maps by Ocdp on Wikimedia Commons.

## License

- **This fork's code:** [GNU GPL-3.0](LICENSE), with one addition: **add-ons** that only depend on this mod and
  use it while the game runs, without copying or modifying its source code, may use any license. Copying or
  modifying this mod's source code, in whole or in part, for your own mod or project is covered by the GPL-3.0.
  Full wording in [NOTICE.md](NOTICE.md).
- **The original Umapyoi code, models and textures** keep their upstream licenses: see the
  [Umapyoi repository](https://github.com/0999312/umapyoi). The original code's MIT notice is kept in
  [LICENSE-MIT](LICENSE-MIT).
- **Racecourse data:** the files for the eleven OpenStreetMap-based venues (`fukushima`, `kokura`, `chukyo`,
  `kyoto`, `nakayama`, `hanshin`, `niigata`, `kawasaki`, `morioka`, `funabashi` and `ohi` in
  `src/main/resources/data/umapyoi/race_course/`, from 0.2.0) are adapted from OpenStreetMap (simplified, widened
  and fitted to the official course figures). They are a derivative database of OpenStreetMap and are licensed
  under the [Open Database License (ODbL) 1.0](https://opendatacommons.org/licenses/odbl/1-0/), not the GPL.
  Data © OpenStreetMap contributors.
- Releases up to 0.1.4 were published under the MIT License, and copies of those releases keep it.

*Uma Musume Pretty Derby* is a trademark of Cygames, Inc. This is a fan-made project. It is not affiliated
with or endorsed by Cygames or the original Umapyoi team.


ENJOYYYYY
