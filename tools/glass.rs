//! Run from repo root with rustc --edition 2024 tools/glass.rs -o glass, then ./glass.
//! RGBA8, row major. Limit light before bilinear filtering (sRGB transfer is convex).
use std::fs;

const ASSET: &str = "android/app/src/main/res/raw/glass_field.bin";
const W: usize = 96;
const H: usize = 192;
const BODY: [u8; 3] = [197, 210, 229];
const ACCENT: [u8; 3] = [255, 137, 141];

fn luminance(rgb: [u8; 3]) -> f64 {
    let [r, g, b] = rgb.map(|v| {
        let c = f64::from(v) / 255.;
        if c <= 0.04045 {
            c / 12.92
        } else {
            ((c + 0.055) / 1.055).powf(2.4)
        }
    });
    0.2126 * r + 0.7152 * g + 0.0722 * b
}

fn exposure(rgb: [f64; 3]) -> [u8; 3] {
    let limit = ((luminance(BODY) + 0.05) / 7.).min((luminance(ACCENT) + 0.05) / 4.5) - 0.052;
    let quantize = |gain: f64| rgb.map(|v| (v * gain * 255.).round() as u8);
    if luminance(quantize(1.)) <= limit {
        return quantize(1.);
    }
    let (mut lo, mut hi) = (0., 1.);
    for _ in 0..14 {
        let mid = (lo + hi) * 0.5;
        if luminance(quantize(mid)) <= limit {
            lo = mid;
        } else {
            hi = mid;
        }
    }
    quantize(lo)
}

fn field() -> Vec<u8> {
    let mut out = Vec::with_capacity(W * H * 4);
    for j in 0..H {
        for i in 0..W {
            let x = (i as f64 + 0.5) / W as f64;
            let y = (j as f64 + 0.5) / H as f64;
            let haze = (-5.4 * ((x - 0.5).powi(2) + ((y - 0.29) * 1.83).powi(2))).exp();
            let ridge = y - 0.68 - 0.092 * (x * 3.6 + 0.42).sin();
            let arc = (0.15 + 0.69 * (2. * x - 1.).abs()) * (-135. * ridge * ridge).exp();
            let mist = (-90. * (y - 0.95 + x * 0.09).powi(2)).exp();
            let iris = (-35. * ((x - 0.87).powi(2) + (y - 0.18).powi(2))).exp();
            out.extend(exposure([
                0.036 + 0.100 * haze + (0.04 + 0.29 * x) * arc + 0.03 * mist + 0.085 * iris,
                0.066 + 0.161 * haze + (0.42 - 0.34 * x) * arc + 0.17 * mist + 0.026 * iris,
                0.115 + 0.245 * haze + (0.48 + 0.22 * x) * arc + 0.30 * mist + 0.19 * iris,
            ]));
            out.push(255);
        }
    }
    out
}

fn main() {
    fs::write(ASSET, field()).unwrap();
}

#[test]
fn shipped_field_and_text_budget() {
    let data = fs::read(ASSET).unwrap();
    assert_eq!(data.len(), W * H * 4);
    assert!(data == field(), "regenerate the glass field");
    for px in data.chunks_exact(4) {
        assert_eq!(px[3], 255);
        let l = luminance([px[0], px[1], px[2]]);
        assert!((luminance(BODY) + 0.05) / (l + 0.05) >= 7.);
        assert!((luminance(ACCENT) + 0.05) / (l + 0.05) >= 4.5);
    }
    // Shader's component-wise ceiling in reading areas, rounded upward.
    let l = luminance([39, 54, 74]);
    assert!((luminance(BODY) + 0.05) / (l + 0.05) >= 7.);
    assert!((luminance(ACCENT) + 0.05) / (l + 0.05) >= 4.5);
}
