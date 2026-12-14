using System.Collections.Generic;
using UnityEngine.UI;

namespace UnityEngine.EventSystems;

[AddComponentMenu("Event/Physics 2D Raycaster")]
[RequireComponent(typeof(Camera))]
public class Physics2DRaycaster : PhysicsRaycaster
{
	protected Physics2DRaycaster()
	{
	}

	public override void Raycast(PointerEventData eventData, List<RaycastResult> resultAppendList)
	{
		if (eventCamera == null)
		{
			return;
		}
		ComputeRayAndDistance(eventData, out var ray, out var distanceToClipPlane);
		if (ReflectionMethodsCache.Singleton.getRayIntersectionAll == null)
		{
			return;
		}
		RaycastHit2D[] array = ReflectionMethodsCache.Singleton.getRayIntersectionAll(ray, distanceToClipPlane, base.finalEventMask);
		if (array.Length != 0)
		{
			int i = 0;
			for (int num = array.Length; i < num; i++)
			{
				SpriteRenderer component = array[i].collider.gameObject.GetComponent<SpriteRenderer>();
				RaycastResult item = new RaycastResult
				{
					gameObject = array[i].collider.gameObject,
					module = this,
					distance = Vector3.Distance(eventCamera.transform.position, array[i].point),
					worldPosition = array[i].point,
					worldNormal = array[i].normal,
					screenPosition = eventData.position,
					index = resultAppendList.Count,
					sortingLayer = ((component != null) ? component.sortingLayerID : 0),
					sortingOrder = ((component != null) ? component.sortingOrder : 0)
				};
				resultAppendList.Add(item);
			}
		}
	}
}
