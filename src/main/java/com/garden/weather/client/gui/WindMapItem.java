package com.garden.weather.client.gui;

import com.garden.weather.client.wind.WindField;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

@SideOnly(Side.CLIENT)
public final class WindMapItem extends Item {
    private final WindField wind;

    public WindMapItem(WindField wind) {
        this.wind = wind;
        setUnlocalizedName("wind_map");
        setTextureName("compass");
        setMaxStackSize(1);
        setCreativeTab(CreativeTabs.tabTools);
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        Minecraft.getMinecraft().displayGuiScreen(new WindMapGui(wind));
        return stack;
    }
}
