package dev.jagoba.skinholder.logic

import dev.jagoba.skinholder.dataservice.repository.ExternalRepository
import dev.jagoba.skinholder.dataservice.roundMarketPrice
import dev.jagoba.skinholder.models.items.UserItem
import dev.jagoba.skinholder.models.registros.RegistroPriceInput
import javax.inject.Inject

class RegistroPriceLogic @Inject constructor(
    private val externalRepository: ExternalRepository,
    private val steamPriceLogic: SteamPriceLogic,
) {

    suspend fun collectPrices(positions: List<UserItem>, onProgress: (Int) -> Unit): List<RegistroPriceInput> {
        val (csFloat, buff) = externalRepository.getMarketPrices()
        return positions.mapIndexed { index, position ->
            val name = position.marketHashName.trim()
            val steam = steamPriceLogic.fetchPrice(name).price
                .takeIf { it.isFinite() }
                ?.toBigDecimal()
                ?.let(::roundMarketPrice)
            RegistroPriceInput(position.itemId, steam, csFloat[name], buff[name]).also { onProgress(index + 1) }
        }
    }
}
