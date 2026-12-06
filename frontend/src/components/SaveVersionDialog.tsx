import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useId, useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { ApiError } from '../api/client'
import { originalRef, versionsApi } from '../api/versions'
import { errorMessage } from '../lib/errors'
import { Alert } from './Alert'
import { Button } from './Button'
import { Dialog } from './Dialog'
import { TextField } from './TextField'

interface Props {
  open: boolean
  onClose: () => void
  resumeId: number
  resumeFileName: string
  jdId: number
  company: string
  accepted: { sourceBulletId: string; rewritten: string }[]
}

/** Label + base (original resume or an earlier version for this job), then saves and opens the diff. */
export function SaveVersionDialog({ open, onClose, resumeId, resumeFileName, jdId, company, accepted }: Props) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const baseId = useId()
  const existing = useQuery({
    queryKey: ['versions', { resumeId, jdId }],
    queryFn: () => versionsApi.list({ resumeId, jdId }),
    enabled: open,
  })
  const [label, setLabel] = useState('')
  const [base, setBase] = useState('original')
  const [labelError, setLabelError] = useState<string>()

  const suggested = `${company} v${(existing.data?.length ?? 0) + 1}`

  const save = useMutation({
    mutationFn: versionsApi.create,
    onSuccess: (v) => {
      queryClient.invalidateQueries({ queryKey: ['versions'] })
      const from = v.parentVersionId ? String(v.parentVersionId) : originalRef(resumeId)
      navigate(`/versions?from=${encodeURIComponent(from)}&to=${v.id}`)
    },
  })

  function onSubmit(e: FormEvent) {
    e.preventDefault()
    const finalLabel = (label || suggested).trim()
    if (finalLabel.length > 100) {
      setLabelError('Keep the label under 100 characters')
      return
    }
    save.mutate({
      resumeId,
      jdId,
      label: finalLabel,
      parentVersionId: base === 'original' ? undefined : Number(base),
      acceptedRewrites: accepted,
    })
  }

  const serverLabelError = save.error instanceof ApiError ? save.error.fieldMap().label : undefined

  return (
    <Dialog open={open} onClose={onClose} title="Save tailored version">
      <form onSubmit={onSubmit} className="space-y-4" noValidate>
        <p className="text-sm text-slate-600">
          {accepted.length} accepted {accepted.length === 1 ? 'rewrite' : 'rewrites'} will be applied. Your original resume isn't
          changed.
        </p>
        {save.isError && !serverLabelError && <Alert>{errorMessage(save.error)}</Alert>}
        <TextField
          label="Label"
          value={label}
          placeholder={suggested}
          onChange={(e) => {
            setLabel(e.target.value)
            setLabelError(undefined)
          }}
          error={labelError ?? serverLabelError}
          hint={`Leave empty to use "${suggested}"`}
          data-autofocus
        />
        <div>
          <label htmlFor={baseId} className="block text-sm font-medium text-slate-700">
            Build on
          </label>
          <select
            id={baseId}
            value={base}
            onChange={(e) => setBase(e.target.value)}
            className="mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm focus:ring-2 focus:ring-indigo-500 focus:outline-none"
          >
            <option value="original">Original · {resumeFileName}</option>
            {existing.data?.map((v) => (
              <option key={v.id} value={v.id}>
                {v.label}
              </option>
            ))}
          </select>
        </div>
        <div className="flex justify-end gap-2">
          <Button type="button" variant="ghost" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" variant="primary" loading={save.isPending}>
            Save version
          </Button>
        </div>
      </form>
    </Dialog>
  )
}
