function Bone({ className = '' }: { className?: string }) {
  return <div className={`skeleton-shimmer rounded-[4px] ${className}`} aria-hidden="true" />;
}

export function HomeSkeleton() {
  return (
    <div className="space-y-5" aria-busy="true" aria-label="Loading dashboard">
      <div className="flex items-end justify-between gap-4">
        <div className="space-y-2">
          <Bone className="h-7 w-48" />
          <Bone className="h-4 w-64" />
        </div>
        <Bone className="h-10 w-28 rounded-2xl" />
      </div>

      {/* Hero placeholder */}
      <div className="rounded-[6px] border border-line bg-surface p-6">
        <Bone className="h-3 w-36" />
        <Bone className="mt-3 h-7 w-64" />
        <Bone className="mt-3 h-4 w-80 max-w-full" />
      </div>

      {/* 4 Bento KPI tiles */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4">
        {[0, 1, 2, 3].map((i) => (
          <div key={i} className="bento-card p-4 sm:p-5 space-y-2.5">
            <Bone className="h-3 w-20" />
            <Bone className="h-8 w-24" />
            <Bone className="h-3 w-28" />
          </div>
        ))}
      </div>

      {/* Split panels */}
      <div className="grid gap-4 lg:grid-cols-3">
        <div className="lg:col-span-2 bento-card p-5 space-y-3">
          <Bone className="h-5 w-44" />
          {[0, 1, 2].map((i) => (
            <div key={i} className="flex items-center gap-3 rounded-2xl border border-line/70 p-3">
              <Bone className="h-5 w-5 rounded-full shrink-0" />
              <div className="flex-1 space-y-1.5">
                <Bone className="h-4 w-3/5" />
                <Bone className="h-3 w-2/5" />
              </div>
              <Bone className="h-5 w-14 rounded-full" />
            </div>
          ))}
        </div>
        <div className="bento-card p-5 space-y-3">
          <Bone className="h-5 w-32" />
          {[0, 1, 2, 3].map((i) => (
            <Bone key={i} className="h-12 w-full rounded-2xl" />
          ))}
        </div>
      </div>
    </div>
  );
}

export function VaultSkeleton() {
  return (
    <div className="space-y-5" aria-busy="true" aria-label="Loading vault">
      <div className="flex items-end justify-between gap-4">
        <div className="space-y-2">
          <Bone className="h-7 w-40" />
          <Bone className="h-4 w-56" />
        </div>
        <Bone className="h-10 w-28 rounded-2xl" />
      </div>
      <div className="bento-card p-4 space-y-3">
        <Bone className="h-10 w-full rounded-xl" />
        <div className="flex gap-2">
          {[0, 1, 2, 3].map((i) => (
            <Bone key={i} className="h-8 w-20 rounded-xl" />
          ))}
        </div>
      </div>
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {[0, 1, 2, 3, 4, 5].map((i) => (
          <div key={i} className="bento-card p-5 space-y-3">
            <div className="flex justify-between gap-2">
              <Bone className="h-5 w-2/3" />
              <Bone className="h-5 w-16 rounded-full" />
            </div>
            <Bone className="h-3 w-1/2" />
            <div className="flex justify-between pt-2">
              <Bone className="h-6 w-24" />
              <Bone className="h-4 w-16" />
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}

export function AssetDetailSkeleton() {
  return (
    <div className="space-y-5" aria-busy="true" aria-label="Loading asset details">
      <Bone className="h-4 w-28" />
      <div className="bento-card p-6 space-y-4">
        <div className="flex justify-between gap-4">
          <div className="space-y-2 flex-1">
            <Bone className="h-7 w-64 max-w-full" />
            <Bone className="h-4 w-48" />
          </div>
          <Bone className="h-10 w-24 rounded-2xl" />
        </div>
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 pt-2">
          {[0, 1, 2, 3].map((i) => (
            <Bone key={i} className="h-16 w-full rounded-2xl" />
          ))}
        </div>
      </div>
      <div className="grid gap-4 lg:grid-cols-2">
        <div className="bento-card p-5 space-y-3">
          <Bone className="h-5 w-44" />
          <Bone className="h-3 w-full rounded-full" />
          <Bone className="h-16 w-full rounded-2xl" />
        </div>
        <div className="bento-card p-5 space-y-3">
          <Bone className="h-5 w-40" />
          <Bone className="h-12 w-full rounded-2xl" />
          <Bone className="h-12 w-full rounded-2xl" />
        </div>
      </div>
    </div>
  );
}

export function ClaimsSkeleton() {
  return (
    <div className="space-y-5" aria-busy="true" aria-label="Loading claims">
      <div className="space-y-2">
        <Bone className="h-7 w-52" />
        <Bone className="h-4 w-72 max-w-full" />
      </div>
      <div className="bento-card p-5 space-y-3">
        <Bone className="h-5 w-48" />
        <Bone className="h-4 w-full" />
        <Bone className="h-10 w-full rounded-2xl" />
      </div>
      <div className="bento-card p-5 space-y-3">
        <Bone className="h-5 w-56" />
        {[0, 1, 2, 3].map((i) => (
          <Bone key={i} className="h-16 w-full rounded-2xl" />
        ))}
      </div>
    </div>
  );
}

export function RouteSkeleton({ pathname }: { pathname: string }) {
  if (pathname.startsWith('/app/vault')) return <VaultSkeleton />;
  if (pathname.startsWith('/app/assets/')) return <AssetDetailSkeleton />;
  if (pathname.startsWith('/app/claims')) return <ClaimsSkeleton />;
  return <HomeSkeleton />;
}
