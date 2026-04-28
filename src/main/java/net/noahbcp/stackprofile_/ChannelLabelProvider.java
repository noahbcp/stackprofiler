package net.noahbcp.stackprofile_;

import ij.ImagePlus;
import ij.ImageStack;
import ij.measure.Calibration;

/**
 * Provides channel labels from various metadata sources.
 * Checks ImagePlus properties, Calibration strings, and ImageStack labels.
 */
public class ChannelLabelProvider {

	/**
	 * Get the label for a channel if available.
	 * Checks ImagePlus properties for "Label" metadata (set via setMetadata("Label", ...)).
	 * Also checks the image's Calibration for channel display names.
	 * 
	 * @param imp The ImagePlus image
	 * @param channel 1-based channel index
	 * @return The channel label, or null if not available
	 */
	public static String getChannelLabel(ImagePlus imp, int channel) {
		if (imp == null) return null;
		
		// Method 1: Check for "Label" property in ImagePlus properties
		// Labels can be set via: imp.setProperty("Label" + channel, "name")
		// or via: imp.setMetadata("Label", "name") for the current position
		
		// Try to get label from ImagePlus properties (array format)
		Object props = imp.getProperty("Labels");
		if (props instanceof String[]) {
			String[] labels = (String[]) props;
			if (channel - 1 < labels.length && labels[channel - 1] != null && !labels[channel - 1].isEmpty()) {
				return labels[channel - 1];
			}
		}
		
		// Try individual property for each channel
		Object labelObj = imp.getProperty("Label" + channel);
		if (labelObj instanceof String) {
			String label = (String) labelObj;
			if (!label.isEmpty()) {
				return label;
			}
		}
		
		// Method 2: Check Calibration for channel display names
		// Note: Some ImageJ versions store channel info in calibration
		Calibration cal = imp.getCalibration();
		if (cal != null) {
			// Try to get the channel name from calibration
			// Some microscopes store channel names in the calibration string
			String calString = cal.toString();
			if (calString != null && !calString.isEmpty()) {
				// Look for patterns like "channel 1: DAPI" or "Ch1: DAPI"
				String[] lines = calString.split("\n");
				for (String line : lines) {
					String lowerLine = line.toLowerCase();
					if ((lowerLine.contains("channel") || lowerLine.contains("ch")) && line.contains(":")) {
						// Try to parse "Channel N: name" format
						String[] parts = line.split(":", 2);
						if (parts.length == 2) {
							String chNum = parts[0].replaceAll("[^0-9]", "");
							try {
								if (!chNum.isEmpty() && Integer.parseInt(chNum) == channel) {
									return parts[1].trim();
								}
							} catch (NumberFormatException e) {
								// Ignore parsing errors
							}
						}
					}
				}
			}
		}
		
		// Method 3: Try to get the label from the current image stack
		// For hyperstacks, each channel might have a label in the ImageStack
		ImageStack stack = imp.getStack();
		if (stack != null) {
			// Try to get the label for the first slice of this channel
			// In hyperstacks, slice labels might be stored in the stack
			int sliceNumber = imp.getStackIndex(channel, 1, 1); // Get stack index for this channel
			if (sliceNumber > 0 && sliceNumber <= stack.getSize()) {
				String label = stack.getSliceLabel(sliceNumber);
				if (label != null && !label.isEmpty()) {
					return label;
				}
			}
		}
		
		return null; // No label found
	}

	/**
	 * Get the color for a channel from LUT (Lookup Table).
	 * Checks multiple sources:
	 * 1. CompositeImage.getChannelLut() for composite images
	 * 2. ImagePlus properties for "LUT_*" (e.g., "LUT_1" = "red")
	 * 3. For Bio-Formats imports (.czi, .nd2, etc.), checks calibration properties
	 * 
	 * @param imp The ImagePlus image
	 * @param channel 1-based channel index
	 * @return The channel color as java.awt.Color, or null if not available
	 */
	public static java.awt.Color getChannelColor(ImagePlus imp, int channel) {
		if (imp == null) return null;
		
		// Method 1: Check if it's a CompositeImage (multi-channel color display)
		if (imp instanceof ij.CompositeImage) {
			ij.CompositeImage ci = (ij.CompositeImage) imp;
			// Get the LUT for this channel
			ij.process.LUT lut = ci.getChannelLut(channel);
			if (lut != null) {
				// Convert LUT color to java.awt.Color using getRGB()
				// For LUT, we can get the color at a specific index
				// Use the LUT's color at the middle of the range
				int colorValue = lut.getRGB(128); // Use mid-range value
				return new java.awt.Color(colorValue);
			}
		}
		
		// Method 2: Check ImagePlus properties for "LUT_*" 
		// Bio-Formats importer may store LUT names like "LUT_1" = "red"
		Object lutObj = imp.getProperty("LUT_" + channel);
		if (lutObj instanceof String) {
			String lutName = ((String) lutObj).toLowerCase();
			// Map common LUT names to colors
			if (lutName.contains("red") || lutName.contains("r")) {
				return java.awt.Color.RED;
			} else if (lutName.contains("green") || lutName.contains("g")) {
				return java.awt.Color.GREEN;
			} else if (lutName.contains("blue") || lutName.contains("b")) {
				return java.awt.Color.BLUE;
			} else if (lutName.contains("cyan")) {
				return java.awt.Color.CYAN;
			} else if (lutName.contains("magenta")) {
				return java.awt.Color.MAGENTA;
			} else if (lutName.contains("yellow")) {
				return java.awt.Color.YELLOW;
			} else if (lutName.contains("white")) {
				return java.awt.Color.WHITE;
			} else if (lutName.contains("orange")) {
				return java.awt.Color.ORANGE;
			} else if (lutName.contains("pink")) {
				return java.awt.Color.PINK;
			}
		}
		
		// Method 3: Check for "Channel_Color_*" property
		Object colorObj = imp.getProperty("Channel_Color_" + channel);
		if (colorObj instanceof String) {
			try {
				return java.awt.Color.decode((String) colorObj);
			} catch (NumberFormatException e) {
				// Ignore parsing errors
			}
		}
		
		// Method 4: For Bio-Formats .czi files, check calibration info
		ij.measure.Calibration cal = imp.getCalibration();
		if (cal != null) {
			String calString = cal.toString();
			if (calString != null && !calString.isEmpty()) {
				// Look for patterns like "Channel 1: red" or "Ch1: #FF0000"
				String[] lines = calString.split("\n");
				for (String line : lines) {
					String lowerLine = line.toLowerCase();
					if ((lowerLine.contains("channel") || lowerLine.contains("ch")) && line.contains(":")) {
						String[] parts = line.split(":", 2);
						if (parts.length == 2) {
							String chNum = parts[0].replaceAll("[^0-9]", "");
							try {
								if (!chNum.isEmpty() && Integer.parseInt(chNum) == channel) {
									String colorStr = parts[1].trim().toLowerCase();
									// Try to parse color name or hex value
									if (colorStr.contains("red") || colorStr.contains("#ff0000")) {
										return java.awt.Color.RED;
									} else if (colorStr.contains("green") || colorStr.contains("#00ff00")) {
										return java.awt.Color.GREEN;
									} else if (colorStr.contains("blue") || colorStr.contains("#0000ff")) {
										return java.awt.Color.BLUE;
									} else if (colorStr.contains("cyan")) {
										return java.awt.Color.CYAN;
									} else if (colorStr.contains("magenta")) {
										return java.awt.Color.MAGENTA;
									} else if (colorStr.contains("yellow")) {
										return java.awt.Color.YELLOW;
									} else if (colorStr.startsWith("#")) {
										try {
											return java.awt.Color.decode(colorStr);
										} catch (NumberFormatException e) {
											// Ignore parsing errors
										}
									}
								}
							} catch (NumberFormatException e) {
								// Ignore parsing errors
							}
						}
					}
				}
			}
		}
		
		return null; // No color found, use default cycling colors
	}
}
