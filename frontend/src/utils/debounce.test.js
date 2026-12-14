import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { debounce } from './debounce'

describe('debounce', () => {
  beforeEach(() => {
    vi.useFakeTimers()
  })

  afterEach(() => {
    vi.useRealTimers()
  })

  it('waits the configured delay before invoking', () => {
    const fn = vi.fn()
    const debounced = debounce(fn, 300)
    debounced('a')
    vi.advanceTimersByTime(299)
    expect(fn).not.toHaveBeenCalled()
    vi.advanceTimersByTime(1)
    expect(fn).toHaveBeenCalledTimes(1)
    expect(fn).toHaveBeenCalledWith('a')
  })

  it('collapses rapid calls and keeps the last arguments', () => {
    const fn = vi.fn()
    const debounced = debounce(fn, 300)
    debounced('a')
    vi.advanceTimersByTime(200)
    debounced('ab')
    vi.advanceTimersByTime(200)
    debounced('abc')
    vi.advanceTimersByTime(300)
    expect(fn).toHaveBeenCalledTimes(1)
    expect(fn).toHaveBeenCalledWith('abc')
  })

  it('flush invokes immediately and returns true only when pending', () => {
    const fn = vi.fn()
    const debounced = debounce(fn, 300)
    expect(debounced.flush()).toBe(false)
    debounced('x')
    expect(debounced.flush()).toBe(true)
    expect(fn).toHaveBeenCalledTimes(1)
    expect(fn).toHaveBeenCalledWith('x')
    vi.advanceTimersByTime(500)
    expect(fn).toHaveBeenCalledTimes(1)
    expect(debounced.flush()).toBe(false)
  })

  it('cancel drops the pending call', () => {
    const fn = vi.fn()
    const debounced = debounce(fn, 300)
    debounced('x')
    expect(debounced.pending()).toBe(true)
    debounced.cancel()
    expect(debounced.pending()).toBe(false)
    vi.advanceTimersByTime(500)
    expect(fn).not.toHaveBeenCalled()
  })

  it('pending reflects scheduled state across invocations', () => {
    const fn = vi.fn()
    const debounced = debounce(fn, 300)
    expect(debounced.pending()).toBe(false)
    debounced()
    expect(debounced.pending()).toBe(true)
    vi.advanceTimersByTime(300)
    expect(debounced.pending()).toBe(false)
    expect(fn).toHaveBeenCalledTimes(1)
  })

  it('supports multiple independent cycles', () => {
    const fn = vi.fn()
    const debounced = debounce(fn, 300)
    debounced('one')
    vi.advanceTimersByTime(300)
    debounced('two')
    vi.advanceTimersByTime(300)
    expect(fn).toHaveBeenCalledTimes(2)
    expect(fn).toHaveBeenNthCalledWith(1, 'one')
    expect(fn).toHaveBeenNthCalledWith(2, 'two')
  })

  it('defaults to 300ms when wait is omitted', () => {
    const fn = vi.fn()
    const debounced = debounce(fn)
    debounced()
    vi.advanceTimersByTime(299)
    expect(fn).not.toHaveBeenCalled()
    vi.advanceTimersByTime(1)
    expect(fn).toHaveBeenCalledTimes(1)
  })
})
