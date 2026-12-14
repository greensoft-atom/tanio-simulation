using System;
using System.Collections.Generic;
using UnityEngine.Animations;
using UnityEngine.Playables;

namespace UnityEngine.Timeline;

[Serializable]
[NotKeyable]
public class AnimationPlayableAsset : PlayableAsset, ITimelineClipAsset, IPropertyPreview
{
	[SerializeField]
	private AnimationClip m_Clip;

	[SerializeField]
	private Vector3 m_Position = Vector3.zero;

	[SerializeField]
	private Quaternion m_Rotation = Quaternion.identity;

	[SerializeField]
	private bool m_UseTrackMatchFields = false;

	[SerializeField]
	private MatchTargetFields m_MatchTargetFields = MatchTargetFieldConstants.All;

	[SerializeField]
	private bool m_RemoveStartOffset = true;

	private AnimationClipPlayable m_AnimationClipPlayable;

	public Vector3 position
	{
		get
		{
			return m_Position;
		}
		set
		{
			m_Position = value;
		}
	}

	public Quaternion rotation
	{
		get
		{
			return m_Rotation;
		}
		set
		{
			m_Rotation = value;
		}
	}

	public bool useTrackMatchFields
	{
		get
		{
			return m_UseTrackMatchFields;
		}
		set
		{
			m_UseTrackMatchFields = value;
		}
	}

	public MatchTargetFields matchTargetFields
	{
		get
		{
			return m_MatchTargetFields;
		}
		set
		{
			m_MatchTargetFields = value;
		}
	}

	internal bool removeStartOffset
	{
		get
		{
			return m_RemoveStartOffset;
		}
		set
		{
			m_RemoveStartOffset = value;
		}
	}

	public AnimationClip clip
	{
		get
		{
			return m_Clip;
		}
		set
		{
			if (value != null)
			{
				base.name = "AnimationPlayableAsset of " + value.name;
			}
			m_Clip = value;
		}
	}

	public override double duration
	{
		get
		{
			if (clip == null)
			{
				return double.MaxValue;
			}
			double result = clip.length;
			if (clip.frameRate > 0f)
			{
				double num = Mathf.Round(clip.length * clip.frameRate);
				result = num / (double)clip.frameRate;
			}
			return result;
		}
	}

	public override IEnumerable<PlayableBinding> outputs
	{
		get
		{
			yield return new PlayableBinding
			{
				streamType = DataStreamType.Animation,
				streamName = "Animation"
			};
		}
	}

	private bool applyRootMotion => m_Position != Vector3.zero || m_Rotation != Quaternion.identity || (m_Clip != null && m_Clip.hasRootMotion);

	public ClipCaps clipCaps
	{
		get
		{
			ClipCaps clipCaps = ClipCaps.All;
			if (m_Clip == null || !m_Clip.isLooping)
			{
				clipCaps &= ~ClipCaps.Looping;
			}
			return clipCaps;
		}
	}

	public override Playable CreatePlayable(PlayableGraph graph, GameObject go)
	{
		AnimationClipPlayable animationClipPlayable = (m_AnimationClipPlayable = AnimationClipPlayable.Create(graph, m_Clip));
		m_AnimationClipPlayable.SetRemoveStartOffset(removeStartOffset);
		Playable result = animationClipPlayable;
		if (applyRootMotion)
		{
			AnimationOffsetPlayable animationOffsetPlayable = AnimationOffsetPlayable.Create(graph, m_Position, m_Rotation, 1);
			graph.Connect(animationClipPlayable, 0, animationOffsetPlayable, 0);
			result = animationOffsetPlayable;
		}
		LiveLink();
		return result;
	}

	public void LiveLink()
	{
	}

	public void ResetOffsets()
	{
		position = Vector3.zero;
		rotation = Quaternion.identity;
	}

	public void GatherProperties(PlayableDirector director, IPropertyCollector driver)
	{
		driver.AddFromClip(m_Clip);
	}
}
