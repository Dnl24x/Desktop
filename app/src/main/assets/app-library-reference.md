# Wippix App Library — visual reference

Primary visual reference: Apple's iOS 27 App Library guide.

https://support.apple.com/en-mt/guide/iphone/iph87abad19a/27/ios/27

Reference layout used for this implementation:
- Search field at the top of the screen.
- Suggestions and Recently Added appear first.
- Automatically organised app categories in a two-column grid.
- Category tiles show large app icons without labels inside the tile; category name sits beneath it.
- Selecting a category opens its app collection; searching shows an alphabetical, instant-results grid.

Material reference:
- Wippix Desktop `lens-test.html` and the matching Android `DesktopGlassShaderSource`.
- Category tiles and search use `LiquidGlassPanel`, which renders the optical edge refraction, restrained body tint, and directional rim lighting rather than a generic frosted overlay.

This is an original Wippix implementation informed by Apple's public interface reference, not Apple's source code or assets.
