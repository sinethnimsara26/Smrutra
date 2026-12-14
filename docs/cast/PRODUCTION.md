# Cast expression development build

Keep the approved R-C and J-D references and generated source grids outside the Android app and public Git. Verify the source hashes against the middle-man character bible before generating. Local review assets go under the cast output directory.

For a reviewed grid with four uncropped, non-overlapping cells, run Export-CastPoseGrid.ps1 with the source sheet, four pose IDs in row-major order and a derivative output directory. It creates lossless 384 by 384 WebP poses. Review each cutout on light and dark backgrounds, including at phone size, before marking it ready. The crop tool assumes the sheet already has clean cell boundaries. Keep rejected images and source grids outside the stage.

Stage-CastAssets.ps1 reads the asset manifest and existing lead map. The manifest follows Test-CastAssets.ps1 with the additional qa field. Mark verified local development poses stage=approved and qa=ready. These flags describe development QA, not user art approval or permission to publish. Use a matching neutral fallback for the same character, outfit and framing. Stage validation checks alpha range, limits dimensions, chooses one outfit per guide and pose, and writes the validated files to android/app/build/localCastAssets. Move any prior staging directory aside before replacing it. Keep the entire staging directory local.

Use the existing Android build script. A build without staged assets uses the original placeholders. Staged assets are read lazily by guide and semantic expression, falling back to neutral and then to the original placeholder. The cache is bounded and decoding runs off the main thread. Do not publish an APK containing review art. Use the isolated audit package for synthetic device checks.

The default development build now stages waist-up derivatives under derivatives/waist. Pass -WaistUp to the grid exporter, keep the taller WebPs and source PNGs separately, and inspect visible fingertips and gesture readability. Lower resting arms may leave the crop. Use a pose-specific higher gesture or a new rendering when the crop cuts an active hand.
