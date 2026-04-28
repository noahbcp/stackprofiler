package net.noahbcp.stackprofile_;

import ij.ImagePlus;
import ij.gui.Roi;
import ij.gui.Line;
import ij.gui.RotatedRectRoi;
import ij.gui.PolygonRoi;
import ij.process.ImageProcessor;

/**
 * Extracts intensity profiles from ROIs (lines, rectangles, rotated rectangles).
 */
public class ProfileExtractor {

	/**
	 * Extract profile from the current ROI for the specified channel.
	 * Channel is 1-based (ImageJ convention).
	 */
	public static double[] extractProfile(ImagePlus imp, Roi roi, int channel) {
		// Save current channel and set to requested channel
		int nChannels = imp.getNChannels();
		int origChannel = imp.getChannel();
		if (nChannels > 1 && channel != origChannel) {
			imp.setC(channel);
		}

		// Get the processor for current position
		ImageProcessor ip = imp.getProcessor();

		// Clone ROI to avoid modifying original
		Roi roiCopy = (Roi) roi.clone();
		imp.setRoi(roiCopy);

		double[] profile = null;

		try {
			if (roiCopy.isLine()) {
				// Line ROI - use getLine for straight lines
				if (roiCopy.getType() == Roi.LINE) {
					Line line = (Line) roiCopy;
					profile = line.getPixels();
				} else {
					// Polyline or freeline - use ProfilePlot logic
					profile = extractIrregularLineProfile(roiCopy, ip);
				}
			} else if (roiCopy.getType() == Roi.RECTANGLE || roiCopy instanceof RotatedRectRoi) {
				// Rectangle or rotated rectangle - convert to line and get profile
				profile = extractRectangleProfile(imp, roiCopy, ip);
			}
		} finally {
			// Restore original channel
			if (nChannels > 1 && channel != origChannel) {
				imp.setC(origChannel);
			}
		}

		return profile;
	}

	/**
	 * Extract profile from irregular line ROI (polyline, freeline).
	 */
	private static double[] extractIrregularLineProfile(Roi roi, ImageProcessor ip) {
		// Use ImageJ's ProfilePlot logic for irregular lines
		PolygonRoi polyRoi = (PolygonRoi) roi;
		float[] xPoints = polyRoi.getFloatPolygon().xpoints;
		float[] yPoints = polyRoi.getFloatPolygon().ypoints;

		if (xPoints.length < 2) {
			return null;
		}

		// Calculate total length and sample at regular intervals
		double totalLength = 0;
		for (int i = 1; i < xPoints.length; i++) {
			double dx = xPoints[i] - xPoints[i-1];
			double dy = yPoints[i] - yPoints[i-1];
			totalLength += Math.sqrt(dx*dx + dy*dy);
		}

		int nSamples = (int) Math.round(totalLength);
		if (nSamples < 1) nSamples = 1;
		double[] profile = new double[nSamples];

		// Sample along the polyline
		int sampleIdx = 0;
		for (int i = 1; i < xPoints.length && sampleIdx < nSamples; i++) {
			double x1 = xPoints[i-1], y1 = yPoints[i-1];
			double x2 = xPoints[i], y2 = yPoints[i];
			double segLen = Math.sqrt((x2-x1)*(x2-x1) + (y2-y1)*(y2-y1));

			if (segLen == 0) continue;

			double step = 1.0; // 1 pixel steps
			for (double t = 0; t < segLen && sampleIdx < nSamples; t += step) {
				double frac = t / segLen;
				double x = x1 + frac * (x2 - x1);
				double y = y1 + frac * (y2 - y1);
				profile[sampleIdx++] = ip.getInterpolatedValue(x, y);
			}
		}

		return profile;
	}

	/**
	 * Extract profile from rectangle or rotated rectangle ROI.
	 * For rectangles, we average across the width/height depending on orientation.
	 * For rotated rectangles, we sample along the major axis.
	 */
	private static double[] extractRectangleProfile(ImagePlus imp, Roi roi, ImageProcessor ip) {
		// For rectangles, we'll treat them like the ImageJ Plot Profile command:
		// - For horizontal rectangles, average across rows
		// - For vertical rectangles, average across columns
		// For rotated rectangles, we sample along the major axis

		if (roi instanceof RotatedRectRoi) {
			// Convert rotated rectangle to a line (matching ImageJ's ProfilePlot behavior)
			// RotatedRectRoi.getParams() returns: [x1, y1, x2, y2, strokeWidth]
			// where (x1,y1) to (x2,y2) defines the line along the rectangle's length
			RotatedRectRoi rrr = (RotatedRectRoi) roi;
			double[] params = rrr.getParams();
			
			if (params.length >= 4) {
				// Use ImageProcessor.getLine() to extract profile along the line
				// This is how ImageJ's ProfilePlot handles straight lines
				double x1 = params[0], y1 = params[1];
				double x2 = params[2], y2 = params[3];
				
				// Get the line profile using ImageProcessor.getLine()
				double[] profile = ip.getLine(x1, y1, x2, y2);
				if (profile != null) {
					return profile;
				}
			}
			
			// Fallback: if conversion fails, try using ProfilePlot
			ij.gui.ProfilePlot pp = new ij.gui.ProfilePlot(imp);
			return pp.getProfile();
		}

		// Regular rectangle - use ImageJ's ProfilePlot logic
		ij.gui.ProfilePlot pp = new ij.gui.ProfilePlot(imp);
		return pp.getProfile();
	}
}
