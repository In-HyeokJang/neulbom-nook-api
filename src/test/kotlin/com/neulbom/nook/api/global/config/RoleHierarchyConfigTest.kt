package com.neulbom.nook.api.global.config

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertTrue
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl
import org.springframework.security.core.authority.SimpleGrantedAuthority

class RoleHierarchyConfigTest {

    @Test
    fun `ROLE_ADMIN 은 ROLE_USER 권한을 상속한다`() {
        val hierarchy = RoleHierarchyImpl.fromHierarchy("ROLE_ADMIN > ROLE_USER")
        val reachable = hierarchy.getReachableGrantedAuthorities(
            listOf(SimpleGrantedAuthority("ROLE_ADMIN")),
        )
        assertTrue(reachable.any { it.authority == "ROLE_USER" })
        assertTrue(reachable.any { it.authority == "ROLE_ADMIN" })
    }
}
