# Platypus • Mottled lower bill

The [Australian Platypus Conservancy](https://platypus.asn.au/the-platypus-bill-push-rods-and-electroreception/) describes two appearances for the underside of a platypus bill, uniform gray or mottled gray. Its [underside photograph](https://platypus.asn.au/wp-content/uploads/2019/06/bill-underside-pattern.jpg) shows uneven patches to either side of a darker center. Both appearances have a dark upper bill. The field drawing represents this variation in the existing freshwater platypus (*Ornithorhynchus anatinus*). The photograph is credited here for reference and is excluded from the game assets.

The game assigns this ordinary marking to one in sixteen new animals and keeps the result. That fraction and persistence are gameplay choices. This entry makes no claim about prevalence, inheritance or lifelong pigment stability in the wild. It has no conditions tied to sex, age, breeding, stress, injury or shiny eligibility. Older animals keep their original bills.

## Painted surface

[The typed layer](bill.art) contains two stamps aligned to the unchanged 64 × 64 skin and the 5 × 2 × 5 bill in `PlatypusModel`. The 16 painted pixels at x10–14, y30–33 make the underside patches. The remaining 11 at x1–13, y35 wrap over the lower rim. Clear cells expose the original charcoal tip. The top, upper rim, embedded rear, eyes, fur, feet and tail are untouched. All 4,096 alpha values match the original skin.

The [comparison](preview.png) uses the Java model’s original and marked skins at identical angles, including the new journal view from below. Together the six views expose every changed texel. In Fauna Minecraftia the plain bill keeps its usual view. The marked bill opens at a pitch of −42° to show both patches. Both can be rotated.

Use the normal [paintCoats workflow](../0.62.106/field-coats/README.md) to reproduce the distributed `textures/coat/platypus.field_a/platypus.png` from the selected sheet and the two brush rows. [The art review](verdict.md) covers the original typed layer. The journal texture test checks the exact paint footprint, target skin and alpha mask.
