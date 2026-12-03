import { useMutation } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { authApi } from '../api/auth'
import { ApiError } from '../api/client'
import { useAuth } from '../auth/useAuth'
import { Alert } from '../components/Alert'
import { Button } from '../components/Button'
import { TextField } from '../components/TextField'
import { AuthLayout } from './AuthLayout'

export default function RegisterPage() {
  const { signIn } = useAuth()
  const navigate = useNavigate()
  const [form, setForm] = useState({ displayName: '', email: '', password: '' })
  const [clientErrors, setClientErrors] = useState<Record<string, string>>({})

  const register = useMutation({
    mutationFn: authApi.register,
    onSuccess: (res) => {
      signIn(res)
      navigate('/', { replace: true })
    },
  })

  const serverFieldErrors = register.error instanceof ApiError ? register.error.fieldMap() : {}
  const errors = { ...serverFieldErrors, ...clientErrors }
  const formError = register.error && Object.keys(serverFieldErrors).length === 0 ? register.error.message : null

  function update(field: keyof typeof form, value: string) {
    setForm((f) => ({ ...f, [field]: value }))
    setClientErrors((e) => ({ ...e, [field]: '' }))
  }

  function onSubmit(e: FormEvent) {
    e.preventDefault()
    const next: Record<string, string> = {}
    if (!form.displayName.trim()) next.displayName = 'Enter your name'
    if (!/^\S+@\S+\.\S+$/.test(form.email.trim())) next.email = 'Enter a valid email address'
    if (form.password.length < 8) next.password = 'Use at least 8 characters'
    setClientErrors(next)
    if (Object.values(next).some(Boolean)) return
    register.mutate({ displayName: form.displayName.trim(), email: form.email.trim(), password: form.password })
  }

  return (
    <AuthLayout title="Create your account" subtitle="Free. Your resumes stay private to you.">
      <form onSubmit={onSubmit} className="space-y-4" noValidate>
        {formError && <Alert>{formError}</Alert>}
        <TextField label="Name" autoComplete="name" required value={form.displayName}
          onChange={(e) => update('displayName', e.target.value)} error={errors.displayName || undefined} />
        <TextField label="Email" type="email" autoComplete="email" required value={form.email}
          onChange={(e) => update('email', e.target.value)} error={errors.email || undefined} placeholder="you@example.com" />
        <TextField label="Password" type="password" autoComplete="new-password" required value={form.password}
          onChange={(e) => update('password', e.target.value)} error={errors.password || undefined} hint="At least 8 characters" />
        <Button type="submit" variant="primary" className="w-full" loading={register.isPending}>
          Create account
        </Button>
        <p className="text-center text-sm text-slate-500">
          Already have an account?{' '}
          <Link to="/login" className="font-medium text-indigo-600 hover:underline">Sign in</Link>
        </p>
      </form>
    </AuthLayout>
  )
}
