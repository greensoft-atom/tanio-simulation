using System;

namespace UnityEngine.Timeline;

internal static class TimelineCreateUtilities
{
	public static string GenerateUniqueActorName(TimelineAsset timeline, string prefix)
	{
		if (!timeline.tracks.Exists((TrackAsset x) => x.name == prefix))
		{
			return prefix;
		}
		int num = 1;
		string newName = prefix + num;
		while (timeline.tracks.Exists((TrackAsset x) => x.name == newName))
		{
			num++;
			newName = prefix + num;
		}
		return newName;
	}

	public static void SaveAssetIntoObject(Object childAsset, Object masterAsset)
	{
		if ((masterAsset.hideFlags & HideFlags.DontSave) != HideFlags.None)
		{
			childAsset.hideFlags |= HideFlags.DontSave;
		}
		else
		{
			childAsset.hideFlags |= HideFlags.HideInHierarchy;
		}
	}

	internal static bool ValidateParentTrack(TrackAsset parent, Type childType)
	{
		if (childType == null || !typeof(TrackAsset).IsAssignableFrom(childType))
		{
			return false;
		}
		if (parent == null)
		{
			return true;
		}
		if (!(Attribute.GetCustomAttribute(parent.GetType(), typeof(SupportsChildTracksAttribute)) is SupportsChildTracksAttribute supportsChildTracksAttribute))
		{
			return false;
		}
		if (supportsChildTracksAttribute.childType == null)
		{
			return true;
		}
		if (childType == supportsChildTracksAttribute.childType)
		{
			int num = 0;
			TrackAsset trackAsset = parent;
			while (trackAsset != null && trackAsset.isSubTrack)
			{
				num++;
				trackAsset = trackAsset.parent as TrackAsset;
			}
			return num < supportsChildTracksAttribute.levels;
		}
		return false;
	}
}
