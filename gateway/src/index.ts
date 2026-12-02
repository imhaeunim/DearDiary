interface Env {
  ASSETS: Fetcher
  BACKEND_ORIGIN: string
  PROXY_SECRET: string
}

const PROXY_PREFIXES = ['/api/', '/oauth2/', '/login/oauth2/']

function isProxyPath(pathname: string): boolean {
  return PROXY_PREFIXES.some((prefix) => pathname.startsWith(prefix))
}

async function proxy(request: Request, env: Env): Promise<Response> {
  const incomingUrl = new URL(request.url)
  const upstreamPath = incomingUrl.pathname === '/api/health' ? '/actuator/health' : incomingUrl.pathname
  const upstreamUrl = new URL(upstreamPath + incomingUrl.search, env.BACKEND_ORIGIN)
  const headers = new Headers(request.headers)

  headers.delete('forwarded')
  headers.delete('x-forwarded-for')
  headers.delete('x-forwarded-host')
  headers.delete('x-forwarded-proto')
  headers.set('x-forwarded-host', incomingUrl.host)
  headers.set('x-forwarded-proto', 'https')
  headers.set('x-deardiary-proxy-secret', env.PROXY_SECRET)

  const upstreamResponse = await fetch(upstreamUrl, {
    method: request.method,
    headers,
    body: request.body,
    redirect: 'manual',
  })
  const responseHeaders = new Headers(upstreamResponse.headers)
  responseHeaders.set('cache-control', 'no-store')

  return new Response(upstreamResponse.body, {
    status: upstreamResponse.status,
    statusText: upstreamResponse.statusText,
    headers: responseHeaders,
  })
}

export default {
  async fetch(request, env): Promise<Response> {
    const url = new URL(request.url)

    if (url.pathname === '/api/health' && request.method !== 'GET') {
      return new Response('Method not allowed', { status: 405, headers: { Allow: 'GET' } })
    }

    if (isProxyPath(url.pathname)) {
      return proxy(request, env)
    }

    return env.ASSETS.fetch(request)
  },
} satisfies ExportedHandler<Env>
