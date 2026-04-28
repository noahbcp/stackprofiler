package net.noahbcp.stackprofile_;

import org.scijava.command.Command;
import org.scijava.plugin.Parameter;
import org.scijava.plugin.Plugin;
import org.scijava.ui.UIService;
import org.scijava.log.LogService;

import net.imagej.legacy.LegacyService;
import ij.IJ;
import ij.ImagePlus;
import ij.gui.Roi;
import ij.gui.Plot;
import ij.measure.Calibration;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/**
 * StackProfile - Multi-color line profile plot plugin for ImageJ2/Fiji.
 * 
 * Replicates the Multi-color line profile plot macro behavior, supporting
 * line, rectangle, and rotated rectangle ROIs on hyperstacks with
 * multi-color profile plots.
 */
@Plugin(type = Command.class, menuPath = "Plugins>Stack Profile")
public class StackProfile_ implements Command {

	@Parameter
	private UIService uiService;

	@Parameter
	private LogService logService;

	@Parameter
	private LegacyService legacyService;

	// Channel selection checkboxes (generated dynamically)
	private ImagePlus imp;
	private Roi roi;
	private boolean isHyperstack;
	private int nChannels, nSlices, nFrames;
	private boolean[] channelSelected;

	@Override
	public void run() {
		// Get current image
		imp = IJ.getImage();
		if (imp == null) {
			IJ.error("StackProfile", "No image is open.");
			return;
		}

		// Get current ROI
		roi = imp.getRoi();
		if (roi == null) {
			IJ.error("StackProfile", "A selection (line or rectangle) is required.");
			return;
		}

		// Validate ROI type
		int roiType = roi.getType();
		boolean validRoi = roi.isLine() || roiType == Roi.RECTANGLE || 
						 (roi instanceof ij.gui.RotatedRectRoi);
		if (!validRoi) {
			IJ.error("StackProfile", "Line, rectangle, or rotated rectangle selection required.");
			return;
		}

		// Get hyperstack info
		isHyperstack = imp.isHyperStack();
		nChannels = imp.getNChannels();
		nSlices = imp.getNSlices();
		nFrames = imp.getNFrames();

		logService.info("StackProfile: Processing " + nChannels + " channels, " + 
					  nSlices + " slices, " + nFrames + " frames");

		// Show channel selection dialog if multi-channel
		if (nChannels > 1) {
			if (!showChannelDialog()) {
				return; // User cancelled
			}
		} else {
			channelSelected = new boolean[]{true};
		}

		// Extract and plot profiles
		plotProfiles();
	}

	/**
	 * Show dialog for channel selection.
	 * Uses slice labels if available (set via setMetadata("Label", ...) or microscope metadata).
	 * Returns true if OK, false if cancelled.
	 */
	private boolean showChannelDialog() {
		String[] channelNames = new String[nChannels];
		boolean[] defaults = new boolean[nChannels];
		
		// Try to get slice labels for channel names
		for (int c = 0; c < nChannels; c++) {
			String label = ChannelLabelProvider.getChannelLabel(imp, c + 1); // 1-based channel index
			channelNames[c] = label != null ? label : "Channel " + (c + 1);
			defaults[c] = true; // Default: all channels selected
		}

		// Use ImageJ's GenericDialog for channel selection
		ij.gui.GenericDialog gd = new ij.gui.GenericDialog("StackProfile - Channel Selection");
		gd.addMessage("Select channels to include in the profile plot:");
		for (int c = 0; c < nChannels; c++) {
			gd.addCheckbox(channelNames[c], defaults[c]);
		}
		gd.showDialog();
		if (gd.wasCanceled()) {
			return false;
		}

		channelSelected = new boolean[nChannels];
		for (int c = 0; c < nChannels; c++) {
			channelSelected[c] = gd.getNextBoolean();
		}
		return true;
	}

	/**
	 * Extract profiles for selected channels and create the multi-color plot.
	 */
	private void plotProfiles() {
		// Get the base profile from the current ROI (using first selected channel)
		double[] baseProfile = ProfileExtractor.extractProfile(imp, roi, 1); // Channel 1-based
		if (baseProfile == null) {
			IJ.error("StackProfile", "Failed to extract profile from ROI.");
			return;
		}

		// Get calibration for x-axis
		Calibration cal = imp.getCalibration();
		String units = cal.getUnits();
		double xInc = cal.pixelWidth;

		// Create x values
		float[] xValues = new float[baseProfile.length];
		for (int i = 0; i < baseProfile.length; i++) {
			xValues[i] = (float)(i * xInc);
		}

		// Create plot
		String title = "StackProfile: " + imp.getTitle();
		Plot plot = new Plot(title, "Distance (" + units + ")", "Intensity");
		
		// Define colors for channels
		// First try to get color from LUT/metadata, fall back to cycling colors
		Color[] defaultColors = {
			Color.CYAN, Color.MAGENTA, Color.YELLOW, Color.RED,
			Color.GREEN, Color.BLUE, Color.WHITE, Color.ORANGE,
			Color.PINK, Color.GRAY
		};

		// Extract and add profiles for each selected channel
		List<float[]> allProfiles = new ArrayList<>();
		List<Color> profileColors = new ArrayList<>();
		List<String> profileLabels = new ArrayList<>();

		for (int c = 0; c < nChannels; c++) {
			if (!channelSelected[c]) {
				continue;
			}

			// Set channel (1-based in ImageJ)
			if (nChannels > 1) {
				imp.setC(c + 1);
			}

			double[] profile = ProfileExtractor.extractProfile(imp, roi, c + 1);
			if (profile == null) {
				logService.warn("Failed to extract profile for channel " + (c + 1));
				continue;
			}

			// Convert to float array
			float[] yValues = new float[profile.length];
			for (int i = 0; i < profile.length; i++) {
				yValues[i] = (float)profile[i];
			}

			allProfiles.add(yValues);
			
			// Get color: try LUT/metadata first, fall back to cycling colors
			Color channelColor = ChannelLabelProvider.getChannelColor(imp, c + 1);
			if (channelColor == null) {
				channelColor = defaultColors[c % defaultColors.length];
			}
			profileColors.add(channelColor);
			
			// Use channel label if available, otherwise fall back to "Channel N"
			String label = ChannelLabelProvider.getChannelLabel(imp, c + 1);
			profileLabels.add(label != null ? label : "Channel " + (c + 1));
		}

	// Reset to original channel
		if (nChannels > 1) {
			imp.setC(imp.getChannel());
		}

		// Add all profiles to plot
		for (int i = 0; i < allProfiles.size(); i++) {
			plot.setColor(profileColors.get(i));
			plot.addPoints(xValues, allProfiles.get(i), Plot.LINE);
		}

		// Use "Full Range (Fit All)" to automatically scale axes to fit all data
		// This must be called AFTER adding all data points
		// This is equivalent to clicking the "Fit All" button in the plot window
		plot.setLimitsToFit(true);

		// Add legend if multiple channels
		if (allProfiles.size() > 1) {
			plot.addLegend(String.join("\n", profileLabels), "auto");
		}

		// Display the plot
		plot.show();
	}
}
