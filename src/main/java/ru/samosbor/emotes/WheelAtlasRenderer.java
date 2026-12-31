package ru.samosbor.emotes;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Procedural Soviet GigaKhrushchevka radial wheel rasterizer (ARGB pixel buffer -> DynamicTexture).
 * Palette harmonized with SamosborGPS TerminalScreen.
 */
public final class WheelAtlasRenderer {
    public static final int DEFAULT_SIZE = 448;
    public static final Identifier TEXTURE_ID = Identifier.fromNamespaceAndPath("samosbor_emotes", "dynamic/wheel");

    // Normalized radii relative to half-size (1.0 = outer edge of texture).
    public static final double R_OUTER_BEZEL = 0.965;
    public static final double R_SECTOR_OUTER = 0.895;
    public static final double R_SECTOR_INNER = 0.355;
    public static final double R_HUB_OUTER = 0.335;

    // Soviet Samosbor color palette (0xAARRGGBB).
    public static final int PAPER = 0xFFF2E5BE;
    public static final int INK = 0xFF171B14;
    public static final int GREEN = 0xFFBFECA1;
    public static final int AMBER = 0xFFFFC16A;
    public static final int AMBER_DIM = 0xFFE6A548;
    public static final int MUTED = 0xFF95AD8A;
    public static final int DARK_CRT = 0xFF101A14;
    public static final int MID_CRT = 0xFF14251C;
    public static final int LINE = 0xFF384A35;
    public static final int RED = 0xFFFA9372;
    public static final int RED_BADGE = 0xFF8A3525;
    public static final int BEZEL_LIT = 0xFF7C805B;
    public static final int BEZEL_MID = 0xFF52583F;
    public static final int BEZEL_DARK = 0xFF25291C;
    public static final int BEZEL_SPEC = 0xFFA8A680;
    public static final int RUST = 0xFF63321E;

    private DynamicTexture dynamicTexture;
    private int lastSize = -1;
    private int lastCount = -1;
    private int lastHovered = -99;
    private boolean lastHubHovered = false;
    private boolean lastSubWheel = false;

    public Identifier ensureTexture(Minecraft mc, int size, int sectorCount, int hoveredSector, boolean hubHovered, boolean isSubWheel) {
        if (dynamicTexture != null
                && lastSize == size
                && lastCount == sectorCount
                && lastHovered == hoveredSector
                && lastHubHovered == hubHovered
                && lastSubWheel == isSubWheel) {
            return TEXTURE_ID;
        }
        int[] pixels = renderWheelPixels(size, sectorCount, hoveredSector, hubHovered, isSubWheel);
        if (dynamicTexture == null || lastSize != size) {
            if (dynamicTexture != null) {
                mc.getTextureManager().release(TEXTURE_ID);
            }
            NativeImage img = new NativeImage(size, size, true);
            writePixels(img, size, pixels);
            dynamicTexture = new DynamicTexture(() -> "samosbor_emotes_wheel", img);
            mc.getTextureManager().register(TEXTURE_ID, dynamicTexture);
        } else {
            NativeImage img = dynamicTexture.getPixels();
            if (img != null) {
                writePixels(img, size, pixels);
                dynamicTexture.upload();
            }
        }
        lastSize = size;
        lastCount = sectorCount;
        lastHovered = hoveredSector;
        lastHubHovered = hubHovered;
        lastSubWheel = isSubWheel;
        return TEXTURE_ID;
    }

    public void close(Minecraft mc) {
        if (dynamicTexture != null) {
            if (mc != null && mc.getTextureManager() != null) {
                mc.getTextureManager().release(TEXTURE_ID);
            } else {
                dynamicTexture.close();
            }
            dynamicTexture = null;
            lastSize = -1;
        }
    }

    private static void writePixels(NativeImage img, int size, int[] argb) {
        for (int y = 0; y < size; y++) {
            int row = y * size;
            for (int x = 0; x < size; x++) {
                img.setPixel(x, y, argb[row + x]);
            }
        }
    }

    /** Pure pixel rasterizer returning size*size ARGB (0xAARRGGBB) pixels. */
    public static int[] renderWheelPixels(int size, int sectorCount, int hoveredSector, boolean hubHovered, boolean isSubWheel) {
        int[] out = new int[size * size];
        double half = size * 0.5;
        double invHalf = 1.0 / half;
        double aa = 1.65 * invHalf;

        double[][] screwPos = new double[8][2];
        double rScrew = 0.930;
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 8.0 + (2.0 * Math.PI * i) / 8.0;
            screwPos[i][0] = Math.cos(a) * rScrew;
            screwPos[i][1] = Math.sin(a) * rScrew;
        }

        double sectorStep = sectorCount > 0 ? (2.0 * Math.PI) / sectorCount : 2.0 * Math.PI;
        double dividerHalfWidth = 0.011;

        for (int py = 0; py < size; py++) {
            double ny = (py + 0.5 - half) * invHalf;
            int row = py * size;
            for (int px = 0; px < size; px++) {
                double nx = (px + 0.5 - half) * invHalf;
                double r = Math.hypot(nx, ny);
                if (r > R_OUTER_BEZEL + aa + 0.025) {
                    continue;
                }

                // Soft outer drop shadow.
                double rShadow = Math.hypot(nx - 0.012, ny - 0.018);
                int dst = 0;
                if (rShadow < R_OUTER_BEZEL + 0.028) {
                    double shA = clamp01((R_OUTER_BEZEL + 0.028 - rShadow) / 0.036);
                    dst = over(dst, withAlpha(0xFF000000, shA * 0.52));
                }

                double angle = Math.atan2(ny, nx);
                // Directional top-left light factor in [-1, 1].
                double light = clamp(-nx * 0.65 - ny * 0.76, -1.0, 1.0);

                // Outer industrial olive steel bezel.
                double outerMask = smoothstep(R_OUTER_BEZEL + aa, R_OUTER_BEZEL - aa, r);
                if (outerMask > 0.0) {
                    int base = lerpColor(BEZEL_DARK, BEZEL_LIT, 0.48 + light * 0.44);
                    // Subtle brushed circular metallic grain.
                    double grain = (hash2(px, py) - 0.5) * 0.06;
                    base = adjustBrightness(base, grain);

                    // Top outer bevel specular highlight and dark outer rim.
                    if (r > R_OUTER_BEZEL - 0.012) {
                        base = lerpColor(base, INK, 0.68);
                    } else if (r > R_OUTER_BEZEL - 0.024) {
                        base = lerpColor(base, light > 0 ? BEZEL_SPEC : BEZEL_DARK, Math.abs(light) * 0.55);
                    }

                    // Sub-wheel Soviet terracotta collar with diagonal hazard ticks.
                    if (isSubWheel && r >= 0.902 && r <= 0.950) {
                        double stripe = Math.sin((angle * 28.0) + (r - 0.925) * 90.0);
                        int collar = stripe > 0.15 ? RED_BADGE : 0xFF3E1C15;
                        double edge = Math.min(smoothstep(0.902, 0.908, r), smoothstep(0.950, 0.944, r));
                        base = lerpColor(base, collar, edge * 0.78);
                    }

                    // Deterministic paint chips / rust on the bezel rim.
                    if (r > R_SECTOR_OUTER + 0.012 && r < R_OUTER_BEZEL - 0.008) {
                        double chip = hash2((int) (angle * 40.0 + 200), (int) (r * 160.0));
                        double fine = hash2(px >> 1, py >> 1);
                        if (chip > 0.93 && fine > 0.62) {
                            base = lerpColor(base, RUST, 0.58);
                        } else if (chip < 0.045 && fine > 0.72) {
                            base = lerpColor(base, BEZEL_DARK, 0.50);
                        }
                    }

                    dst = over(dst, withAlpha(base, outerMask * 0.96));
                }

                // Sector ring (CRT translucent olive-dark plate).
                double sectorOuterMask = smoothstep(R_SECTOR_OUTER + aa, R_SECTOR_OUTER - aa, r);
                double sectorInnerMask = smoothstep(R_SECTOR_INNER - aa, R_SECTOR_INNER + aa, r);
                double ringMask = sectorOuterMask * sectorInnerMask;
                if (ringMask > 0.0) {
                    int idx = sectorCount > 0 ? WheelGeometry.sectorForAngle(angle, sectorCount) : -1;
                    boolean isHovered = idx == hoveredSector && sectorCount > 0;

                    double radT = clamp01((r - R_SECTOR_INNER) / (R_SECTOR_OUTER - R_SECTOR_INNER));
                    int crt = lerpColor(0xFF0E1812, 0xFF182A20, radT * 0.85);

                    // Faint CRT scanlines + radial dial ticks.
                    if ((py & 3) == 0) {
                        crt = adjustBrightness(crt, -0.06);
                    }
                    double tickPhase = ((angle + Math.PI * 2.0) * 36.0 / (Math.PI * 2.0));
                    double tickDist = Math.abs(tickPhase - Math.round(tickPhase));
                    if (r > R_SECTOR_OUTER - 0.045 && r < R_SECTOR_OUTER - 0.012 && tickDist < 0.07) {
                        crt = lerpColor(crt, isHovered ? AMBER : LINE, isHovered ? 0.65 : 0.45);
                    }

                    // Faint concentric technical ring.
                    if (Math.abs(r - 0.635) < 0.0035) {
                        crt = lerpColor(crt, isHovered ? AMBER_DIM : 0xFF283B2B, isHovered ? 0.35 : 0.45);
                    }

                    double alpha = isHovered ? 0.93 : 0.84;
                    if (isHovered) {
                        int warm = lerpColor(0xFF2B311E, 0xFF5D4622, radT * 0.82);
                        crt = lerpColor(crt, warm, 0.86);
                        // Bright amber outer arc & subtle inner arc glow.
                        if (r > R_SECTOR_OUTER - 0.032) {
                            double arcT = smoothstep(R_SECTOR_OUTER - 0.032, R_SECTOR_OUTER - 0.010, r);
                            crt = lerpColor(crt, AMBER, arcT * 0.95);
                        } else if (r < R_SECTOR_INNER + 0.018) {
                            double inT = smoothstep(R_SECTOR_INNER + 0.018, R_SECTOR_INNER + 0.002, r);
                            crt = lerpColor(crt, AMBER_DIM, inT * 0.80);
                        }
                    } else if (r > R_SECTOR_OUTER - 0.014) {
                        crt = lerpColor(crt, isSubWheel ? 0xFF6B3529 : BEZEL_DARK, 0.72);
                    }

                    // Recessed radial dividers between sectors.
                    if (sectorCount > 1) {
                        double rel = angle + Math.PI / 2.0 + sectorStep * 0.5;
                        rel = rel % (2.0 * Math.PI);
                        if (rel < 0) rel += 2.0 * Math.PI;
                        double inSector = rel % sectorStep;
                        double distToEdgeRad = Math.min(inSector, sectorStep - inSector);
                        double arcDist = distToEdgeRad * r;
                        if (arcDist < dividerHalfWidth + aa) {
                            boolean edgeHovered = false;
                            if (hoveredSector >= 0) {
                                int curSec = (int) Math.floor(rel / sectorStep);
                                int prevSec = Math.floorMod(curSec - 1, sectorCount);
                                int nextSec = Math.floorMod(curSec + 1, sectorCount);
                                boolean nearPrev = inSector < sectorStep * 0.5;
                                edgeHovered = curSec == hoveredSector || (nearPrev ? prevSec : nextSec) == hoveredSector;
                            }
                            double divMask = smoothstep(dividerHalfWidth + aa, dividerHalfWidth - aa * 0.6, arcDist);
                            int divColor = edgeHovered ? AMBER : (arcDist < 0.004 ? INK : 0xFF4B553B);
                            crt = lerpColor(crt, divColor, divMask * (edgeHovered ? 0.95 : 0.88));
                        }
                    }

                    dst = over(dst, withAlpha(crt, ringMask * alpha));
                }

                // Thin dark gap ring separating sector plate from hub.
                double gapMask = smoothstep(R_SECTOR_INNER + aa, R_SECTOR_INNER - aa, r)
                        * smoothstep(R_HUB_OUTER - aa, R_HUB_OUTER + aa, r);
                if (gapMask > 0.0) {
                    dst = over(dst, withAlpha(INK, gapMask * 0.94));
                }

                // Inner center hub.
                double hubMask = smoothstep(R_HUB_OUTER + aa, R_HUB_OUTER - aa, r);
                if (hubMask > 0.0) {
                    int hub;
                    double bezelWidth = 0.028;
                    if (r > R_HUB_OUTER - bezelWidth) {
                        int ringCol = hubHovered ? AMBER
                                : isSubWheel ? RED
                                : lerpColor(BEZEL_DARK, BEZEL_LIT, 0.50 + light * 0.40);
                        hub = ringCol;
                        if (r > R_HUB_OUTER - 0.006) hub = lerpColor(hub, INK, 0.6);
                    } else {
                        double t = clamp01(r / (R_HUB_OUTER - bezelWidth));
                        hub = lerpColor(hubHovered ? 0xFF283726 : MID_CRT, hubHovered ? 0xFF1A2518 : DARK_CRT, t);
                        if ((py & 3) == 0) hub = adjustBrightness(hub, -0.05);
                        if (r > R_HUB_OUTER - bezelWidth - 0.009) {
                            hub = lerpColor(hub, hubHovered ? AMBER : LINE, 0.82);
                        }
                        // Small Soviet crimson КПГХ crest bar near top of hub.
                        if (Math.abs(nx) < 0.145 && ny > -0.250 && ny < -0.212) {
                            hub = isSubWheel ? 0xFFA23E2B : RED_BADGE;
                        } else if (Math.abs(nx) < 0.130 && ny > -0.212 && ny < -0.205) {
                            hub = PAPER;
                        }
                        // Subtle bottom amber accent tick inside hub.
                        if (Math.abs(nx) < 0.08 && ny > 0.242 && ny < 0.254) {
                            hub = hubHovered ? AMBER : 0xFF566B4F;
                        }
                    }
                    dst = over(dst, withAlpha(hub, hubMask * 0.96));
                }

                // 8 slotted Soviet brass/iron screws on the outer steel bezel.
                if (r > R_SECTOR_OUTER && r < R_OUTER_BEZEL) {
                    for (int i = 0; i < screwPos.length; i++) {
                        double sdx = nx - screwPos[i][0];
                        double sdy = ny - screwPos[i][1];
                        double sd = Math.hypot(sdx, sdy);
                        if (sd < 0.024) {
                            double sm = smoothstep(0.023, 0.019, sd);
                            double sLight = clamp((-sdx - sdy) * 32.0, -1.0, 1.0);
                            int screwCol = lerpColor(0xFF474834, 0xFFB0AA7E, 0.50 + sLight * 0.45);
                            if (sd > 0.017) {
                                screwCol = 0xFF282B1E;
                            } else {
                                // Rotated screwdriver slot per screw.
                                double sa = i * 0.72 + 0.35;
                                double slot = Math.abs(-sdx * Math.sin(sa) + sdy * Math.cos(sa));
                                if (slot < 0.0042 && sd < 0.014) {
                                    screwCol = 0xFF1E2016;
                                }
                            }
                            dst = over(dst, withAlpha(screwCol, sm));
                            break;
                        }
                    }
                }

                out[row + px] = dst;
            }
        }
        return out;
    }

    private static double hash2(int x, int y) {
        int n = x * 374761393 + y * 668265263;
        n = (n ^ (n >>> 13)) * 1274126177;
        return ((n ^ (n >>> 16)) & 0xFFFF) / 65535.0;
    }

    private static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    private static double clamp01(double v) {
        return clamp(v, 0.0, 1.0);
    }

    private static double smoothstep(double e0, double e1, double x) {
        double t = clamp01((x - e0) / (e1 - e0));
        return t * t * (3.0 - 2.0 * t);
    }

    private static int withAlpha(int argb, double alpha) {
        int a = (int) Math.round(clamp01(alpha) * 255.0);
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    private static int lerpColor(int a, int b, double t) {
        double u = clamp01(t);
        int ar = (a >>> 16) & 0xFF, ag = (a >>> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >>> 16) & 0xFF, bg = (b >>> 8) & 0xFF, bb = b & 0xFF;
        int r = (int) Math.round(ar + (br - ar) * u);
        int g = (int) Math.round(ag + (bg - ag) * u);
        int bl = (int) Math.round(ab + (bb - ab) * u);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    private static int adjustBrightness(int argb, double delta) {
        int r = (int) Math.round(clamp(((argb >>> 16) & 0xFF) + delta * 255.0, 0, 255));
        int g = (int) Math.round(clamp(((argb >>> 8) & 0xFF) + delta * 255.0, 0, 255));
        int b = (int) Math.round(clamp((argb & 0xFF) + delta * 255.0, 0, 255));
        return (argb & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    /** Porter-Duff src-over compositing in ARGB. */
    private static int over(int dst, int src) {
        int sa = (src >>> 24) & 0xFF;
        if (sa == 0) return dst;
        if (sa == 255) return src;
        int da = (dst >>> 24) & 0xFF;
        double sA = sa / 255.0;
        double dA = da / 255.0;
        double outA = sA + dA * (1.0 - sA);
        if (outA <= 1e-6) return 0;
        int sr = (src >>> 16) & 0xFF, sg = (src >>> 8) & 0xFF, sb = src & 0xFF;
        int dr = (dst >>> 16) & 0xFF, dg = (dst >>> 8) & 0xFF, db = dst & 0xFF;
        int r = (int) Math.round((sr * sA + dr * dA * (1.0 - sA)) / outA);
        int g = (int) Math.round((sg * sA + dg * dA * (1.0 - sA)) / outA);
        int b = (int) Math.round((sb * sA + db * dA * (1.0 - sA)) / outA);
        int a = (int) Math.round(clamp01(outA) * 255.0);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
