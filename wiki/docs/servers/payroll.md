---
title: Coins and payroll
description: Use your own coins, change wages, and pay a judge, a mayor or a builder.
keywords: [economy, coins, currency, money, payroll, salary, pay, payday, wage, vanilla, gold, custom coin]
---

## Coins

{{ item("bronze_coin") }} 64 bronze = {{ item("brass_coin") }} 1 brass, 64 brass = {{ item("silver_coin") }} 1 silver, 64 silver = {{ item("gold_coin") }} 1 gold

Any item can be a coin, for example:

```text
/straja config set economy.bronzeCoin minecraft:copper_ingot
/straja config set economy.brassCoin minecraft:iron_ingot
/straja config set economy.silverCoin minecraft:gold_ingot
/straja config set economy.goldCoin minecraft:diamond
```

`economy.tierRatio` changes the 64. An item that does not exist falls back to the coin of Straja.

## Pay anybody

The payroll is for people outside the force too. They earn while they are online and active.

```text
/straja payroll rank add judge 6
/straja payroll member add <player> judge
```

Now this player earns 6 brass an hour and collects it with `/strajasalary claim`.

```text
/straja payroll rank set judge 8
/straja payroll member del <player>
/straja payroll members
/straja payroll payday
/straja payroll pay <player> <amount>
/straja payroll ledger
```

These need operator level 2.

## Wages of the force

They are in `salary.perGrade`, in bronze. See [Wages](../settings/force.md#salary).
