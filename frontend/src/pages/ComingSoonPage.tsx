import { EmptyState } from '../components/EmptyState'
import { PageHeader } from '../components/PageHeader'

/** Placeholder for pages built in later phases, so navigation works end to end now. */
export default function ComingSoonPage({ title, subtitle, phase }: { title: string; subtitle: string; phase: number }) {
  return (
    <>
      <PageHeader title={title} subtitle={subtitle} />
      <EmptyState title="Coming soon" body={`This page is built in Phase ${phase}.`} />
    </>
  )
}
