/** The cover picture at the top of the pages before sign-in, as on Home. */
export const AuthCover = () => (
  <>
    <div aria-hidden="true" className="cover h-[46dvh]!">
      {/* eslint-disable-next-line @next/next/no-img-element -- the app's own picture, already in the two sizes it needs */}
      <img src="/pwa/cover-1600.webp" srcSet="/pwa/cover-900.webp 900w, /pwa/cover-1600.webp 1600w" sizes="(min-width: 640px) 100vw, 600px" alt="" fetchPriority="high" />
    </div>
    <div aria-hidden="true" className="cover-top" />
  </>
);
