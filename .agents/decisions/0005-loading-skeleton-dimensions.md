# 0005 Loading skeleton dimensions

## Status

Accepted.

## Context

The Home, Registros and Items skeletons were shorter or laid out differently
from the cards they replace (for example 116dp against about 183dp for an
item), so the list jumped when data arrived. The real cards size their text
rows by the font line height, which is not a whole number of dp: measured on
the emulator at font scale 1, a 16sp bold title is 21.7dp tall, a 14sp row
19.4dp, an 11sp label 14.9dp, and an outlined `TextInputLayout` reserves
5.3dp above its 56dp box for the floating label.

## Decision

- Each skeleton mirrors its card: same outer size, margins, padding,
  elevation and stroke, and every text line becomes a container with the
  measured line height in fractional dp (`21.7dp`, `19.4dp`, `2.45dp` and
  `2.7dp` margins around label and value blocks, `13.3dp` above the price box)
  with a smaller block centred inside it.
- Icon buttons are drawn as blocks the size of their visible part (24dp icons,
  40dp circles) placed where the real ones are.
- Dimensions stay as dp literals in the layouts, like the rest of the
  repository.
- Measured with `uiautomator dump` at 360×640dp (density 2), 411×914dp
  (density 2.625) and 800×1280dp (density 2), with the skeleton drawn over the
  loaded list: cards and blocks match within 1px.

## Consequences

- With a font scale other than 1 the text rows grow and the skeleton rows do
  not, so a small shift remains there.
- Changing a card's text appearance, padding or controls requires the same
  change in its skeleton (`card_skeleton_*`, `item_skeleton_*`).
