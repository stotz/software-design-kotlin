package ch.typedef.design.patterns.gof.singleton.kotlin

import ch.typedef.design.patterns.gof.singleton.SafeHolderContractTest

class LazyHolderTest : SafeHolderContractTest() {
    override fun holder(create: () -> Any) = Holder(LazyHolder(create)::get)
}
