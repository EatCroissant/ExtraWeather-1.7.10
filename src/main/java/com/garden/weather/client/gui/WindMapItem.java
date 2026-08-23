package com.garden.weather.client.gui;

import com.garden.weather.client.camera.*;
import com.garden.weather.client.command.*;
import com.garden.weather.client.debug.*;
import com.garden.weather.client.effects.*;
import com.garden.weather.client.events.*;
import com.garden.weather.client.gui.*;
import com.garden.weather.client.proxy.*;
import com.garden.weather.client.render.*;
import com.garden.weather.client.wind.*;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

@SideOnly(Side.CLIENT)
public final class WindMapItem extends Item {
    public WindMapItem() {
        setUnlocalizedName("wind_map");
        setTextureName("compass");
        setMaxStackSize(1);
        setCreativeTab(net.minecraft.creativetab.CreativeTabs.tabTools);
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        Minecraft.getMinecraft().displayGuiScreen(new WindMapGui());
        return stack;
    }
}
