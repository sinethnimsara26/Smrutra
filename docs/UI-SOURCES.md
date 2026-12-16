# Journey UI sources

The following MIT implementations informed the native Compose controls.

- [Path and node geometry](https://github.com/sanidhyy/duolingo-clone/blob/954feb1f067d3920379898f6bdd90d0528a0cb54/app/(main)/learn/lesson-button.tsx). Adapted the eight-step winding idea, raised face, exposed lip, and exterior progress. Smrutra uses three alignments, its own art and progress values.
- [Spring press mechanics](https://github.com/Sandipan006/react-native-3d-animated-buttons/blob/a0efbb8c0fa6a95597b0bad393b283d4544470ca/src/components/AnimatedButton/AnimatedButton.tsx). Adapted the stationary base and translated face. Compose supplies press and cancellation state, while the app controller owns lesson commit guards. Motion preferences bypass the spring.
- [Raised button](https://github.com/Open-Apps-Studio/lingo-lessons/blob/dcdd61268126c780499ef5e74a5874d2f9bb99b8/src/components/duo-button.tsx). Adapted the matching travel and lip heights. The Compose layout reserves the same footprint during press and release and allows text to wrap at large font scales.

The Compose implementation lives in GameButton.kt and JourneyScreen.kt. The source licenses are in the licenses directory. These changes add no runtime dependency.
