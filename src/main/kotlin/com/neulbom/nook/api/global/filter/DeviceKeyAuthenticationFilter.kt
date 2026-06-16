package com.neulbom.nook.api.global.filter

import com.neulbom.nook.api.domain.device.DeviceRepository
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.authentication.AbstractAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter

@Component
class DeviceKeyAuthenticationFilter(
    private val deviceRepository: DeviceRepository,
) : OncePerRequestFilter() {

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        val deviceKey = request.getHeader("X-Device-Key")
        if (deviceKey != null && SecurityContextHolder.getContext().authentication == null) {
            val device = deviceRepository.findByDeviceKey(deviceKey)
            if (device != null && device.isActive) {
                SecurityContextHolder.getContext().authentication =
                    DeviceAuthenticationToken(device.id.toString())
            }
        }
        chain.doFilter(request, response)
    }
}

class DeviceAuthenticationToken(deviceId: String) : AbstractAuthenticationToken(
    listOf(SimpleGrantedAuthority("ROLE_DEVICE")),
) {
    private val deviceId = deviceId
    init { isAuthenticated = true }
    override fun getCredentials(): Any? = null
    override fun getPrincipal(): String = deviceId
}
