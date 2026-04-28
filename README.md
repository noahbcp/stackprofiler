# StackProfile

A Fiji/ImageJ2 plugin for generating multi-colour line profile plots from hyperstacks.

This plugin is an implementation of the popular [Multi-colour Line Profile Plot](https://github.com/KeesStraatman/Multi-color-line-profile-plot) macro, producing the same styled output whilst supporting the standard ImageJ ROI types (lines, rectangles, and rotated rectangles).

## Installation

1. Download the most recent JAR file from the releases or build it with Maven.
2. Place in `Fiji.app/plugins/` directory
3. Restart Fiji

```
git clone https://github.com/noahbcp/vidfret.git
mvn package -f "pom.xml"
```

## Usage

1. Open an image (hyperstack, RGB, or single-channel)
2. Draw a line, rectangle, or rotated rectangle ROI
3. Run `Plugins > Stack Profile`
4. Select your channels and click OK
