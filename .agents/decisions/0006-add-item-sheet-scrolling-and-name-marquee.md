# 0006 Add item sheet scrolling and item name marquee

## Status

Accepted.

## Context

The add item bottom sheet stacked the search field, a 280dp catalog list, the
quantity and price fields and the add button in a plain `LinearLayout`. With
the soft keyboard open on short screens the last fields were laid out with
zero height, so the average purchase price could not be typed. Wrapping the
content in a `NestedScrollView` fixed that, but `BottomSheetBehavior` (Material
1.14) only tracks the first nested scrolling child, the root, to decide whether
a drag moves the sheet: dragging down inside a scrolled catalog collapsed or
dismissed the sheet instead of scrolling the list.

The item card name uses `ellipsize="marquee"`. `TextView` resets the
`scrollHorizontally` XML attribute in its constructor, so long names wrapped
into several lines and the marquee only scrolled the first one.

## Decision

- The sheet content is a `NestedScrollView`, the sheet opens expanded with
  `skipCollapsed`, and an `OnItemTouchListener` on the catalog sets
  `isDraggable = false` while the list is being touched and restores it on
  `ACTION_UP` and `ACTION_CANCEL`.
- `UserItemAdapter` calls `setHorizontallyScrolling(true)` on the name in the
  view holder instead of setting `scrollHorizontally` in the layout.

## Consequences

- Moving these settings back to XML, or disabling nested scrolling on the
  root, brings back the hidden price field or the sheet closing while the
  catalog is scrolled.
- Drags inside the catalog never move the sheet; the sheet is dismissed from
  its header or outside it.
