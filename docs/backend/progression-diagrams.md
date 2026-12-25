# Progression in Diagrams

Status: **v1.1** (2026-12-25, R43: the exp of a life as built, D117), confirmed numbers (R16, D74–D82), built in player-service
and the game-server. The same rules as in `progression.md` and `economy-and-shop.md`, as pictures. If a picture and a rule
differ, the rule in those files is right.

**How to see the diagrams**: GitHub shows them directly. In VS Code, open the preview with `Ctrl+Shift+V`.

| Colour | Meaning |
|---|---|
| yellow | feature points, gems, rewards |
| violet | player level and grade |
| blue | cannon and battle |
| green | done |
| red | stop: something is missing |

## 1. The whole game is one loop

The left side is fast and starts again with every life. The right side only grows. They meet at two arrows.

```mermaid
flowchart LR
  subgraph BATTLE["Battle: one life, minutes"]
    direction TB
    J["Join a room"] --> S["Destroy shapes and tanks"]
    S --> L["Battle level 1–70<br/>skill points, class, buff"]
    L --> E["The life is over"]
  end
  subgraph ACCOUNT["Account: for ever"]
    direction TB
    X["Player exp and blue gems"] --> P["Player level 1–100<br/>grade 1–20"]
    P --> R["Feature points, gem gifts,<br/>tank class choices"]
    R --> C["8 cannon features<br/>level 0–10"]
  end
  BATTLE -- "result of the life" --> ACCOUNT
  ACCOUNT -- "small bonus, unlocked classes" --> BATTLE
  classDef battle fill:#a9e4f6,stroke:#0f7fa3,color:#14242b
  classDef level fill:#c5cdff,stroke:#5563c9,color:#14242b
  classDef gift fill:#ffe07a,stroke:#b38f00,color:#14242b
  class J,S,L,E,C battle
  class P level
  class X,R gift
```

## 2. One battle life

This part is like the original game. On the screen it's called "battle level", so nobody mixes it up with the player level.

```mermaid
flowchart TB
  subgraph LIFE["One life"]
    direction LR
    A["Battle level 1<br/>Simple"] --> B["15<br/>choose a<br/>tier 1 class"]
    B --> C["30<br/>choose a<br/>tier 2 class"]
    C --> D["45<br/>choose a<br/>tier 3 class"]
    D --> F["60<br/>choose<br/>1 of 4 buffs"]
    F --> G["70<br/>maximum,<br/>60 skill points"]
  end
  LIFE -- "tank destroyed" --> R["Result is saved:<br/>exp, gems, quests"]
  R --> N["New life as Simple<br/>battle level = (old level − 1) ÷ 2"]
  N --> LIFE
  classDef battle fill:#a9e4f6,stroke:#0f7fa3,color:#14242b
  classDef gift fill:#ffe07a,stroke:#b38f00,color:#14242b
  classDef stop fill:#ffc9c6,stroke:#c2383d,color:#14242b
  class A,B,C,D,F,G battle
  class R gift
  class N stop
```

| Destroyed at battle level | 10 | 20 | 30 | 45 | 60 | 70 |
|---|---|---|---|---|---|---|
| New life starts at | 4 | 9 | 14 | 22 | 29 | 34 |

If the new life starts at level 15 or higher, the class choice comes back at once.

## 3. Where player exp comes from

```mermaid
flowchart LR
  L["One life<br/>battle exp earned ÷ 16 + 5 per active minute<br/>at most 600"] --> X["Player exp"]
  W["Match won (qualified)<br/>+100, not in the 600"] --> X
  Q["Daily quest<br/>+100 each"] --> X
  B["Exp box from the shop<br/>500, 2,000 or 6,000"] --> X
  R["Reward box<br/>events"] --> X
  X --> N{"Enough for the next level?<br/>100 + 80 × (level − 1)"}
  N -- no --> K["The exp stays<br/>inside the level"]
  N -- yes --> U["Level-up, see chapter 4"]
  U -- "check again" --> N
  classDef level fill:#c5cdff,stroke:#5563c9,color:#14242b
  classDef gift fill:#ffe07a,stroke:#b38f00,color:#14242b
  class L,W,Q,B,R gift
  class X,U level
```

There's no fixed exp per kill (D117): a kill gives battle exp (25 % of (the victim's battle exp + 10), for a bot half of it), and
that counts in "battle exp earned". The exp that a respawn keeps isn't earned again. The numbers are settings
(`battle.score-per-exp` 16, `battle.exp-per-minute` 5, `battle.exp-cap` 600, `battle.win-bonus-exp` 100). One result can give
more than one level-up. Level and exp are never lost.

## 4. One player level-up: a point, or a grade with a gift

```mermaid
flowchart LR
  U["Player level-up"] --> Q{"New level 6, 11,<br/>16, 21, … 96?"}
  Q -- "yes: every 5th" --> G["New grade and gem gift<br/>50 × grade blue"]
  Q -- "no: the other 4" --> P["1 feature point"]
  G --> O{"Grade 3, 5, 7, … 19?"}
  O -- yes --> F["The next feature level opens"]
  O -- no --> Z["Ready"]
  F --> Z
  P --> C{"Level 15, 30, 45,<br/>60, 75 or 90?"}
  C -- yes --> K["Also 1 tank class choice"]
  C -- no --> Z
  K --> Z
  classDef level fill:#c5cdff,stroke:#5563c9,color:#14242b
  classDef gift fill:#ffe07a,stroke:#b38f00,color:#14242b
  classDef battle fill:#a9e4f6,stroke:#0f7fa3,color:#14242b
  classDef done fill:#bfe8c5,stroke:#2f8a42,color:#14242b
  class U,G level
  class P gift
  class F,K battle
  class Z done
```

**80 points + 19 gifts = 99 level-ups.** 8 features × 10 levels need exactly 80 points.

## 5. One round: 10 player levels

Every round works like this one. The example is round 2, player level 11 to 20.

```mermaid
flowchart LR
  A["Level 11<br/>grade 3, gift 150 blue<br/>feature level 2 opens"] --> B["Levels 12, 13, 14, 15<br/>4 points"]
  B --> C["Level 16<br/>grade 4, gift 200 blue"]
  C --> D["Levels 17, 18, 19, 20<br/>4 points"]
  D --> E["Level 21<br/>round 3 starts<br/>feature level 3 opens"]
  B -. "level 15" .-> K["1 tank class choice"]
  B --> F["8 points: all 8 features<br/>from level 1 to level 2<br/>8 × 200 = 1,600 blue"]
  D --> F
  F --> S["Cannon level 16: first star<br/>bonus +4 %"]
  classDef level fill:#c5cdff,stroke:#5563c9,color:#14242b
  classDef gift fill:#ffe07a,stroke:#b38f00,color:#14242b
  classDef battle fill:#a9e4f6,stroke:#0f7fa3,color:#14242b
  class A,C,E level
  class B,D gift
  class F,K,S battle
```

The player doesn't have to raise all features. Points can be saved, and one feature can go up to the open level first.
Table of all 10 rounds: `progression.md` §3.3.

## 6. One cannon upgrade

```mermaid
flowchart LR
  S["Choose a feature<br/>from level n − 1 to n"] --> A{"1 free point?"}
  A -- no --> A1["Play on until<br/>the next level-up"]
  A -- yes --> B{"Level n open?<br/>grade 2n − 1"}
  B -- no --> B1["Wait for the round<br/>or raise another feature"]
  B -- yes --> C{"Enough gems?<br/>n × 100 blue<br/>or n × 10 red"}
  C -- no --> C1["Play, quests, login<br/>or shop"]
  C -- yes --> D["Pay, feature level + 1<br/>+2 % for ever"]
  D --> E["Counts from the next<br/>time you join a room"]
  classDef battle fill:#a9e4f6,stroke:#0f7fa3,color:#14242b
  classDef stop fill:#ffc9c6,stroke:#c2383d,color:#14242b
  classDef done fill:#bfe8c5,stroke:#2f8a42,color:#14242b
  class S battle
  class A1,B1,C1 stop
  class D,E done
```

**Example**: Bullet Damage from level 1 to 2 needs 1 point, grade 3 (player level 11) and 200 blue or 20 red.

## 7. Gems: where they come from and where they go

The amounts are for a free player with 1 hour per day, on average until level 100. The arena number is an estimate.

```mermaid
flowchart LR
  subgraph FREE["Free: about 586 blue per day"]
    direction LR
    G1["Arena gems: 300<br/>60 gems × 5, daily limit"]
    G2["Daily quests: 120<br/>4 of 5 done, 30 each"]
    G3["Daily login: 93<br/>650 per 7 days"]
    G4["Grade gifts: 73<br/>10,450 until level 100"]
  end
  subgraph MONEY["Real money"]
    M1["Blue packs"]
    M2["Red packs"]
  end
  P["Guild payouts,<br/>events"] --> BLUE[("Blue gems")]
  FREE --> BLUE
  M1 --> BLUE
  M2 --> RED[("Red gems")]
  RED -- "1 red = 10 blue, one way" --> BLUE
  subgraph USE["Spend"]
    direction LR
    F["Cannon features<br/>44,000 blue or 4,400 red"]
    T["Tank classes<br/>1,500 or 3,000 blue, or red"]
    K["Looks: skins, cannon shapes, avatars<br/>each one only blue or only red"]
    Q["Equipment<br/>20–100 blue, or red"]
    X["Exp boxes<br/>150–1,300 blue, or red"]
    N["New guild<br/>500 blue"]
  end
  BLUE --> USE
  RED --> USE
  classDef gift fill:#ffe07a,stroke:#b38f00,color:#14242b
  classDef blue fill:#a9e4f6,stroke:#0f7fa3,color:#14242b
  classDef red fill:#ffc9c6,stroke:#c2383d,color:#14242b
  class G1,G2,G3,G4,P gift
  class M1,BLUE blue
  class M2,RED red
```

About half of the free gems (53 %) are needed for the cannon features. The other half is free for classes, looks and equipment.
Red gems can't pay for a new guild.

## 8. Cannon level, stars and strength

Cannon level = all 8 feature levels added together. Every 16 upgrades give one star over the tank. The player levels below are the
earliest possible ones.

```mermaid
flowchart LR
  A["Cannon level 0<br/>no star"] --> B["16: ★<br/>player level 20"]
  B --> C["32: ★★<br/>player level 40"]
  C --> D["48: ★★★<br/>player level 60"]
  D --> E["64: ★★★★<br/>player level 80"]
  E --> F["80: ★★★★★<br/>player level 100"]
  classDef battle fill:#a9e4f6,stroke:#0f7fa3,color:#14242b
  class A,B,C,D,E,F battle
```

The stars are only for show. The strength comes from the features, 2 % per feature level. **Bars = now, line = before the new plan:**

```mermaid
xychart-beta
  title "Highest feature bonus at each player level"
  x-axis "Player level" [10, 20, 30, 40, 50, 60, 70, 80, 90, 100]
  y-axis "Bonus in %" 0 --> 24
  bar [2, 4, 6, 8, 10, 12, 14, 16, 18, 20]
  line [4, 8, 12, 16, 20, 20, 20, 20, 20, 20]
```

VIP adds up to 5 %. Feature and VIP together are limited to 25 % (setting `bonus.cap-pct`).

## 9. Tank classes: the account owns them, the battle uses them

Both levels count: the **player level** decides which classes you own, the **battle level** decides when you may change. Example
for one complete line:

```mermaid
flowchart TB
  subgraph OWN["Account: which classes are mine"]
    A1["Free for everybody<br/>Double Gun"] --> A2["Start gift: 1 choice<br/>Triple Gun"] --> A3["Player level 15: 1 choice<br/>Hexa Threat"]
  end
  subgraph NOW["This life: which class I drive"]
    B0["Battle level 1<br/>Simple"] --> B1["Battle level 15<br/>Double Gun"] --> B2["Battle level 30<br/>Triple Gun"] --> B3["Battle level 45<br/>Hexa Threat"]
  end
  A1 -- allows --> B1
  A2 -- allows --> B2
  A3 -- allows --> B3
  classDef level fill:#c5cdff,stroke:#5563c9,color:#14242b
  classDef battle fill:#a9e4f6,stroke:#0f7fa3,color:#14242b
  class A1,A2,A3 level
  class B0,B1,B2,B3 battle
```

How a class becomes mine:

```mermaid
flowchart LR
  S["Choose a class"] --> P{"Parent class<br/>already mine?"}
  P -- no --> P1["Unlock the<br/>parent first"]
  P -- yes --> C{"Free class<br/>choice left?"}
  C -- yes --> D["The class is mine for ever"]
  C -- no --> L{"Player level 10 (tier 2)<br/>or 20 (tier 3)?"}
  L -- no --> L1["Wait for the level"]
  L -- yes --> G{"Enough gems?<br/>tier 2: 1,500 blue or 150 red<br/>tier 3: 3,000 blue or 300 red"}
  G -- no --> G1["Play, quests<br/>or shop"]
  G -- yes --> D
  classDef level fill:#c5cdff,stroke:#5563c9,color:#14242b
  classDef stop fill:#ffc9c6,stroke:#c2383d,color:#14242b
  classDef done fill:#bfe8c5,stroke:#2f8a42,color:#14242b
  class S level
  class P1,L1,G1 stop
  class D done
```

There are 7 free choices: the start gift and the player levels 15, 30, 45, 60, 75 and 90. That's enough for 3 complete lines + 1
more class.

## 10. What the server does

### 10.1 After a life

```mermaid
sequenceDiagram
  autonumber
  participant G as Game server
  participant R as ranking-service
  participant P as player-service
  participant C as Phone
  G->>C: life summary (score, kills, number of gems)
  G->>R: result of the life, with its own id
  Note over R: one transaction:<br/>save the life, statistics, boards, event
  R->>P: event ResultRecorded
  Note over P: one transaction:<br/>lock the player,<br/>exp, level, grade, gem gift,<br/>arena gems × 5 (limit 300 per day),<br/>wallet and ledger, quests, used equipment
  P->>R: event ProfileChanged (if the level changed)
  C->>P: GET /me
  P-->>C: new level, points, gems
```

If a message arrives twice, the second one is ignored. If one step of a transaction fails, the whole transaction is taken back and
tried again later. `ProfileChanged` also goes to the lobby.

### 10.2 One cannon upgrade

```mermaid
sequenceDiagram
  autonumber
  participant C as Phone
  participant P as player-service
  participant D as MySQL tanio_player
  C->>P: upgrade Bullet Damage, pay blue, expected price 200
  P->>D: lock the row of the player
  P->>D: read feature levels and wallet
  Note over P: free points = points of all reached levels<br/>minus upgrades used
  alt point, grade, price and gems are right
    P->>D: wallet −200, ledger row
    P->>D: feature level + 1, VIP points + 200
    P->>D: store the answer, commit
    P-->>C: new feature level and wallet
  else something is missing
    P->>D: roll back
    P-->>C: error with the reason, nothing has changed
  end
```

If the phone repeats the same request, it gets the stored answer. So nobody pays twice.

### 10.3 Changing a number while the game is running

```mermaid
flowchart LR
  A["Admin changes a row"] --> T[("Rule table<br/>or setting")]
  T -- "after at most 60 s" --> S["All services have<br/>the new number"]
  S --> P["Points, choices, grades:<br/>right at once for old and new players"]
  S --> Q["Prices: a phone with an old price<br/>gets SHOP_PRICE_CHANGED and loads the new one"]
  S --> B["Bonus %: from the next<br/>time a player joins a room"]
  classDef gift fill:#ffe07a,stroke:#b38f00,color:#14242b
  classDef done fill:#bfe8c5,stroke:#2f8a42,color:#14242b
  class A,T gift
  class P,Q,B done
```

| You want to change | Table or setting |
|---|---|
| Level curve, grades, points, gem gifts, class choices | `player_level_rule` |
| Feature price, opening grade, bonus % | `feature_rule` |
| Highest total bonus (25 %) | `bonus.cap-pct` |
| Value and daily limit of arena gems | `pickup.blue-per-gem`, `pickup.daily-cap-blue` |
| Upgrades per star (16) | `cannon.levels-per-star` |
| Price, size and daily limit of exp boxes | `shop_offer`, `item_def`, `exp-box.daily-limit` |
| Quest and login rewards | `quest_def`, `daily_login_rule` |

Which number to change for which problem: `progression-plan.md` §5.

## 11. Tables behind it

Only the columns for the progression. All columns: `database-schema.md` §4.

```mermaid
erDiagram
  player ||--o{ player_feature : "upgrades"
  player ||--o{ player_tank_class : "owns"
  player ||--|{ wallet : "has 2"
  player ||--o{ wallet_tx : "ledger"
  player ||--o{ player_daily : "daily limits"
  player_level_rule ||--o{ player : "rule for the level"
  feature_rule ||--o{ player_feature : "rule for the feature level"
  player {
    BIGINT account_id PK
    INT level "1 to 100"
    BIGINT exp "inside the level"
    BIGINT total_exp
  }
  player_level_rule {
    INT level PK
    INT grade "1 to 20"
    BIGINT exp_to_next
    INT feature_points "0 or 1"
    INT class_choices "0 or 1"
    JSON reward "gem gift"
  }
  feature_rule {
    INT feature PK "0 to 7"
    INT level PK "1 to 10"
    INT required_grade
    BIGINT price_blue
    BIGINT price_red
    INT bonus_pct
  }
  player_feature {
    BIGINT account_id PK
    INT feature PK
    INT level "0 to 10"
  }
  player_tank_class {
    BIGINT account_id PK
    CODE class_code PK
    CODE source "CHOICE, PURCHASE, ADMIN"
  }
  wallet {
    BIGINT account_id PK
    CODE currency PK "BLUE, RED"
    BIGINT balance
  }
  wallet_tx {
    BIGINT id PK
    BIGINT account_id
    BIGINT delta
    CODE reason "LEVEL_REWARD, FEATURE_UPGRADE"
  }
  player_daily {
    BIGINT account_id PK
    DATE game_day PK
    INT pickup_blue "limit 300"
    INT exp_boxes "limit 0 = none"
  }
```

Grade, free points, free class choices, cannon level and stars aren't stored. The service calculates them from these tables.
